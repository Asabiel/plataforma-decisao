---
id: ADR-0004
tipo: adr
camada: contexto-projeto
status: aceita
data: 2026-12-24
atualizado_em: 2026-12-24
decisores: [Usuário, Agente Arquiteto]
tags: [adr, kubernetes, multi-no, alta-disponibilidade, graceful-shutdown, outbox, probes, kustomize]
---

# ADR-0004 — Prontidão Kubernetes Multi-Nó, Telemetria de Execução e Alta Disponibilidade do Control Plane

## Contexto e Declaração do Problema
Os runtimes isolados (`engine-runtime` e `kie-engine-runtime`) já operam *stateless*, sem MongoDB e com troca atômica *lock-free* em memória. Contudo, para operação segura em cluster Kubernetes com múltiplos nós/zonas e *autoscaling* (HPA), uma auditoria técnica identificou lacunas operacionais críticas:
1. ***Readiness* prematura:** pods podiam entrar no balanceamento do `Service` antes do bootstrap HTTP ou da pré-compilação DMN, retornando `503 ENGINE_NOT_READY`.
2. **Ausência de *graceful shutdown* / `preStop`:** `SIGTERM` podia encerrar requisições em voo durante *rolling updates* e *scale-down*.
3. **Falsos alertas `OFFLINE` por `24h`:** pods encerrados de forma controlada desapareciam sem aviso, permanecendo como `OFFLINE` até o TTL de `runtime_instances`.
4. **Concorrência de Outbox no `control-plane` multi-réplica:** múltiplas réplicas podiam ler e despachar o mesmo snapshot `PENDING` em `rule_snapshots` e `kie_snapshots`.
5. **Segurança e observabilidade container:** faltavam flags JVM *container-aware*, `control-plane/Dockerfile`, exposição `/actuator/prometheus` no `control-plane`/`engine-runtime`, identidade padronizada via Downward API e manifestos Kustomize multi-nó.

---

## Fatores de Decisão
- **Zero-Downtime & Autonomia (`RN-008`, `RN-018`):** *liveness* não pode depender de Kafka/Control Plane/MongoDB transitório; *readiness* só deve liberar tráfego quando apto a avaliar.
- **Retrocompatibilidade (`BACKWARD-compatible`):** evolução do payload Kafka `plataforma-decisao.runtime.heartbeat.v1` deve preservar compatibilidade com mensagens legadas sem `executionsLastMinute`, `lifecycleState`, `nodeName` ou `podNamespace`.
- **Latência O(1) no Hot Path (`RN-017`):** telemetria de execuções no último minuto não pode adicionar contenção ou I/O em `POST /api/v1/evaluate`.
- **Simplicidade Operacional:** usar primitivos nativos de MongoDB (`findAndModify` lease), Spring Boot 4 (`server.shutdown: graceful`, health probe groups) e Kustomize (`base` + `overlays/{dev,prod}`) sem adicionar Redis ou coordenadores externos.

---

## Decisão Tomada

1. **Probes Kubernetes Independentes:**
   - `liveness`: grupo contendo apenas `livenessState`, evitando *CrashLoopBackOff* por falha transitória de Kafka/Control Plane (`RN-008`).
   - `readiness`: grupo contendo `readinessState,snapshotReadiness` (`SnapshotReadinessHealthIndicator` / `KieSnapshotReadinessHealthIndicator`). Controlado por `app.readiness.require-snapshot` (`true` em `prod`/base K8s; `false` em `dev`/local para motores ainda sem versão publicada).

2. **Graceful Shutdown + Sinalização Monotônica `SHUTDOWN`:**
   - `server.shutdown: graceful` e `spring.lifecycle.timeout-per-shutdown-phase: 30s` nos 3 serviços.
   - Nos manifestos K8s: `lifecycle.preStop` com `sleep 10` e `terminationGracePeriodSeconds: 45` (margem de 5s sobre `10 + 30`).
   - No `@PreDestroy` dos runtimes, emissão única de heartbeat com `lifecycleState = "SHUTDOWN"` (timeout curto, falha apenas em `WARN`). No `control-plane`, remoção condicional monotônica (`_id == id && lastHeartbeatAt <= timestamp`) em `runtime_instances`, impedindo que um `SHUTDOWN` atrasado apague um pod já reiniciado.

3. **Telemetria de Execuções em Janela Móvel (`RN-017`):**
   - Novo `SlidingWindowCounter` em `decision-core` usando ring buffer circular de 60 buckets de 1 segundo (`AtomicLong` + `LongAdder`, `O(1)` *lock-free*).
   - `control-plane` assume `0L` quando `executionsLastMinute` está ausente (legado) ou quando a instância está `OFFLINE`, rejeitando valores negativos para DLT. Expõe também gauge Micrometer `plataforma_decisao_executions_last_minute` por `engineType`.

4. **Claim Atômico de Outbox no MongoDB (`control-plane` HA):**
   - Adição dos campos de controle de *lease* `publicationDispatch.claimUntil` e `publicationDispatch.claimOwner` em `rule_snapshots` e `kie_snapshots`, apoiados pelos novos índices `idx_rule_snapshots_outbox_pending_claim` e `idx_kie_snapshots_outbox_pending_claim` (nomes novos evitam `IndexOptionsConflict` em bancos existentes).
   - `findPendingForRelay` reivindica cada documento via `mongoTemplate.findAndModify` com *lease* de `30s`; `markDispatchSent` e `markDispatchFailedAttempt` limpam os campos (`$unset`).

5. **Trade-off Kafka Fan-out & Consumer Groups Efêmeros:**
   - Mantém-se `groupId` único por réplica (`<prefix>.<engineKey>.<instanceId>`) com `enable-auto-commit: false` e `ack-mode: record`, preservando fan-out completo sem rebalanceamento cruzado entre réplicas.
   - **Trade-off documentado:** em ambientes com alto churn de pods (HPA/deploys frequentes), configurar `offsets.retention.minutes` adequado no broker Kafka (ex.: `1440` ou `60` minutos) para expiração automática de metadados de grupos inativos, e disparar bootstrap HTTP em `ConsumerStartedEvent` + `ApplicationReadyEvent`. A migração futura para atribuição manual de partições (`assign()`) fica reservada caso a volumetria de pods exija zero grupos no broker.

6. **Container Hardening & Manifestos Kustomize:**
   - Dockerfiles multi-stage `eclipse-temurin:25-jdk` -> `25-jre` para os 3 serviços backend (`control-plane`, `engine-runtime`, `kie-engine-runtime`), com usuário não-root fixo UID/GID `10001`, `HEALTHCHECK` em `/actuator/health/readiness` e `JAVA_TOOL_OPTIONS` container-aware (`-XX:MaxRAMPercentage=75.0 -XX:InitialRAMPercentage=50.0 -XX:+ExitOnOutOfMemoryError -Djava.io.tmpdir=/tmp`).
   - Manifestos Kustomize em `infra/k8s/base/` + `overlays/{dev,prod}/` com `Deployment`, `Service`, `ConfigMap`, `HPA`, `PodDisruptionBudget`, `topologySpreadConstraints`, `podAntiAffinity`, `securityContext` (`readOnlyRootFilesystem: true`, `capabilities.drop: ["ALL"]`, `seccompProfile: RuntimeDefault`) e `ServiceMonitor` coletando `/actuator/prometheus`.

---

## Consequências

### Positivas
- *Rolling updates* e *scale-down* drenam requisições em voo sem erro `502`/`503` e sem falsos alertas `OFFLINE` na topologia.
- `control-plane` opera com `2+` réplicas sem disparo duplicado no Outbox Relay e com métricas Prometheus nativas.
- Identidade de Pod/Nó padronizada via Downward API (`POD_NAME`, `POD_IP`, `NODE_NAME`, `POD_NAMESPACE`).
- Pacote Kustomize pronto e validado (`kubectl kustomize`) para ambientes `dev` e `prod`.

### Negativas / Trade-offs
- `offsets.retention.minutes` no broker Kafka precisa ser monitorado em clusters com centenas de ciclos HPA diários.
- `readOnlyRootFilesystem: true` exige montagem explícita de `emptyDir` em `/tmp` (e diretórios de cache/run no Nginx do frontend).
- A criação dos novos índices `*_outbox_pending_claim` coexiste com os índices legados `*_outbox_pending` em bancos antigos até remoção manual planejada por DBA.
