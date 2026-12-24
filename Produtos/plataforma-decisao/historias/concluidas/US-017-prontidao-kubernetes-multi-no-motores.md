---
id: US-017
epico: EP-005
titulo: "Preparar motores (nativo e Apache KIE) e Control Plane para operação em cluster Kubernetes multi-nó"
status: concluida
prioridade: alta
regras_negocio: [RN-007, RN-008, RN-010, RN-015, RN-016, RN-018]
adrs: [ADR-0001, ADR-0002, ADR-0003, ADR-0004]
atualizado_em: 2026-12-24
tags: [historia, kubernetes, multi-no, alta-disponibilidade, hpa, graceful-shutdown, ep-005]
---

# US-017 — Preparar motores (nativo e Apache KIE) e Control Plane para operação em cluster Kubernetes multi-nó

> **História Evolutiva em 4 Camadas:** Consulte [quality-gates.md](../../../../vault/04-qualidade/quality-gates.md) para validar DoR e DoD.

---

## Camada 1 — Visão de Negócio (`criar-historia-negocio`)

### 1.1 Contexto e Valor de Negócio
Os motores isolados atuais (`engine-runtime` e `kie-engine-runtime`) já possuem excelentes fundações para nuvem (*stateless*, zero MongoDB, *Virtual Threads*, troca atômica *lock-free* em memória, `groupId` único por réplica no Kafka, imagens multi-stage não-root e `management.endpoint.health.probes.enabled: true`).

Contudo, **uma auditoria técnica do código atual mostra que eles ainda NÃO estão prontos para produção em cluster Kubernetes multi-nó**, devido a **8 lacunas concretas**:
1. ***Readiness* prematura:** `RuntimeHealthIndicator` e `KieRuntimeHealthIndicator` retornam sempre `Health.up()` mesmo antes do bootstrap HTTP e da pré-compilação DMN, permitindo que o `Service` K8s envie tráfego e devolva `503 ENGINE_NOT_READY` em *rollouts* e *scale-out*.
2. **Ausência de *graceful shutdown* e `preStop`:** nenhum dos 3 serviços define `server.shutdown: graceful` nem `spring.lifecycle.timeout-per-shutdown-phase`, arriscando cortar requisições em voo durante *rolling updates* e *scale-down*.
3. **Vazamento potencial de *consumer groups* efêmeros no Kafka:** `groupId = <prefix>.<engineKey>.<instanceId>` cria um novo grupo a cada pod efêmero; após dezenas/centenas de deploys ou ciclos HPA, grupos órfãos se acumulam no cluster Kafka. Além disso, há janela de corrida entre `ApplicationReadyEvent` (bootstrap HTTP) e a atribuição efetiva da partição pelo consumer Kafka.
4. **Falta de tuning JVM container-aware e ausência de `control-plane/Dockerfile`:** os Dockerfiles dos runtimes não configuram `MaxRAMPercentage`, `InitialRAMPercentage` nem `ExitOnOutOfMemoryError`, `engine-runtime/Dockerfile` não possui `HEALTHCHECK`, e o `control-plane` ainda não possui `Dockerfile`.
5. **Identidade de Pod/Nó inconsistente sem Downward API:** `engine-runtime` envia `hostAddress` (IP) enquanto `kie-engine-runtime` envia `hostName`; nenhum dos dois lê `POD_NAME`, `POD_IP`, `NODE_NAME` ou `POD_NAMESPACE` da Downward API do Kubernetes.
6. **Outbox Relays sem *claim* distribuído no `control-plane` multi-réplica:** `PublicationOutboxScheduler` e `KieDmnPublicationOutboxScheduler` varrem registros pendentes sem *lease* atômico no MongoDB, podendo disparar publicações duplicadas quando `control-plane` rodar em `2+` réplicas; além disso, `/actuator/prometheus` não está exposto no `control-plane`.
7. **Falsos alertas `OFFLINE` por `24h` em *rolling updates* e *scale-down*:** pods encerrados de forma controlada param de enviar heartbeat sem aviso, ficando exibidos como `OFFLINE` na topologia até expirar o TTL de `24h`.
8. **Ausência de manifestos Kubernetes multi-nó:** não existem arquivos Kustomize (`Deployment`, `Service`, `HPA`, `PodDisruptionBudget`, `topologySpreadConstraints`/`podAntiAffinity`, `securityContext` endurecido e `ServiceMonitor`).

Resolver essas 8 lacunas viabiliza execução resiliente em múltiplos nós/zonas com *zero-downtime*, *autoscaling* e visibilidade limpa no Portal Único.

### 1.2 Narrativa da História
- **Como** Engenheiro de Plataforma / SRE (`PER-02`) e representante dos Sistemas Consumidores (`PER-03`)
- **Quero** que os motores (`engine-runtime` e `kie-engine-runtime`) e o `control-plane` suportem *readiness* real, *graceful shutdown*, sinalização de encerramento limpo (`SHUTDOWN`), identidade de Pod/Nó, *lease* distribuído de outbox, tuning JVM em containers e manifestos Kubernetes multi-nó
- **Para que** deploys, *autoscaling* (HPA) e falhas de nó/zona ocorram com `0%` de perda de requisições em voo e sem poluição de falsos alertas no Portal nem grupos órfãos no Kafka.

### 1.3 Regras de Negócio Vinculadas
*(Todas registradas em [regras-negocio.md](../../contexto/regras-negocio.md))*
- `RN-007`: Isolamento estrito de snapshot por `ENGINE_KEY` em cada pod.
- `RN-008`: Autonomia offline em memória e não-bloqueio da avaliação REST síncrona se o broker/Control Plane falhar.
- `RN-010`: Janela `ONLINE`/`OFFLINE` (`30s`) e `DEFASADA` na topologia.
- `RN-015`: Pré-compilação DMN fora do caminho crítico de avaliação.
- `RN-016`: Segregação por `engineType` e chave composta `(engineType, engineKey)` na topologia.
- `RN-018` *(proposta)*: *Readiness* vinculada ao bootstrap/compilação quando aplicável, *graceful shutdown* drenando chamadas em voo, sinal `SHUTDOWN` evitando falsos alertas `OFFLINE`, identidade via Downward API e distribuição multi-nó com PDB e `topologySpreadConstraints`.

### 1.4 Critérios de Aceite de Negócio
- `CA-01` **Probes Kubernetes confiáveis:** `startupProbe`, `readinessProbe` e `livenessProbe` operam de forma independente; o pod só entra no balanceamento do `Service` quando pronto para avaliar (após bootstrap/compilação quando houver versão publicada, ou em modo explícito pré-publicação), e perda transitória de Control Plane/Kafka não reinicia um pod que já possui snapshot válido em memória (`RN-008`).
- `CA-02` ***Graceful shutdown* sem erros em voo:** Ao receber `SIGTERM`, os 3 serviços drenam requisições em andamento antes de fechar o servidor HTTP, combinados com `lifecycle.preStop` para respeitar a propagação do `EndpointSlice`/`kube-proxy`, mantendo `0%` de erros `502`/`503` em *rolling updates* e *scale-down*.
- `CA-03` **Encerramento limpo na topologia (`SHUTDOWN`):** No desligamento gracioso, o pod emite um evento de encerramento controlado para que o `control-plane` o remova da visão ativa sem deixá-lo como falso alerta `OFFLINE` por `24h` no Portal (enquanto quedas abruptas/`SIGKILL` continuam virando `OFFLINE` pela `RN-010`).
- `CA-04` **Fan-out Kafka seguro e sem vazamento em multi-nó:** A inicialização garante ordem determinística entre assinatura Kafka e bootstrap HTTP (sem perder publicações emitidas no boot) e evita acúmulo de *consumer groups* órfãos no Kafka após múltiplos ciclos de deploy/HPA.
- `CA-05` **Alta disponibilidade do `control-plane` e identidade Downward API:** `control-plane` executa com `2+` réplicas usando *claim* atômico nos Outbox Relays (sem publicações duplicadas) e expõe `/actuator/prometheus`; os runtimes reportam `POD_NAME`, `POD_IP`, `NODE_NAME` e `POD_NAMESPACE` de forma padronizada.
- `CA-06` **Imagens container endurecidas e manifestos Kubernetes:** Os 3 serviços possuem `Dockerfile` com usuário não-root, tuning JVM para cgroups (`MaxRAMPercentage`, `ExitOnOutOfMemoryError`) e compatibilidade com `readOnlyRootFilesystem: true`; diretório `infra/k8s/` (Kustomize `base` + `overlays/{dev,prod}`) entrega `Deployment`, `Service`, `HPA`, `PodDisruptionBudget`, `topologySpreadConstraints`/`podAntiAffinity`, `securityContext` restritivo e `ServiceMonitor`.

### 1.5 Escopo, Fora de Escopo e Dependências
- **Inclui:**
  - Evolução de probes, *graceful shutdown*, `SHUTDOWN` no heartbeat, Downward API, bootstrap/fan-out Kafka e *lease* de Outbox no backend.
  - Hardening de Dockerfiles (incluindo novo `control-plane/Dockerfile`).
  - Manifestos Kustomize (`base` + `overlays/{dev,prod}`) em `Produtos/plataforma-decisao/infra/k8s/` e ajuste visual opcional de `nodeName` na topologia Angular.
- **Não inclui (fora de escopo desta fatia):**
  - Provisionamento de clusters EKS/GKE/AKS via Terraform/Pulumi.
  - Service Mesh (Istio/Linkerd) ou GitOps (ArgoCD/Flux).
- **Dependências:** `US-005`, `US-006`, `US-013` e `US-014` (totalmente compatível com os campos aditivos de telemetria previstos na `US-016`).

---

## Camada 2 — Refinamento Técnico / Engenharia de Software (`refinar-historia-tecnica`)

### 2.1 Análise de Impacto Arquitetural
- **Decisão Arquitetural / ADR:** Recomenda-se registrar **`ADR-0004-prontidao-kubernetes-multi-no.md`** durante a execução para documentar formalmente a estratégia de probes, fan-out Kafka sem grupos órfãos, `SHUTDOWN` no heartbeat e *lease* distribuído no MongoDB.
- **Backend `engine-runtime` & `kie-engine-runtime`:**
  - **Probes dedicadas:**
    - Novo `SnapshotReadinessHealthIndicator` / `KieSnapshotReadinessHealthIndicator` incluído **apenas** no grupo `readiness`:
      ```yaml
      management:
        endpoint:
          health:
            probes:
              enabled: true
            group:
              liveness:
                include: livenessState
              readiness:
                include: readinessState,snapshotReadiness
      ```
    - Controlado por `app.readiness.require-snapshot` (`${APP_READINESS_REQUIRE_SNAPSHOT:true}`): enquanto o bootstrap inicial ainda não concluiu (ou se `require-snapshot=true` e não há snapshot carregado), `/actuator/health/readiness` retorna `503 OUT_OF_SERVICE`. Se o motor nunca teve versão publicada e `require-snapshot=false`, fica `UP` assim que o bootstrap responde `404` limpo.
    - `liveness` permanece independente (`livenessState`), evitando *CrashLoopBackOff* em indisponibilidade transitória do Control Plane ou Kafka (`RN-008`).
  - ***Graceful Shutdown*:**
    - `server.shutdown: graceful` e `spring.lifecycle.timeout-per-shutdown-phase: 30s` em `application.yml`.
    - `preStop` no K8s (`sleep 10`) antes do `SIGTERM` para dar tempo de propagação do `EndpointSlice`.
  - **Ordem Determinística Kafka + Anti-Vazamento de Consumer Groups:**
    - Consolidar bootstrap HTTP após `ConsumerStartedEvent` **com atribuição efetiva de partições** (`ConsumerRebalanceListener` / `ContainerPartitionAssigned` ou `ConsumerStartedEvent` com confirmação de `assignedPartitions`), eliminando a janela de perda de eventos emitidos durante o boot.
    - Estratégia anti-vazamento de grupos efêmeros: usar **política sem commit de offsets de grupo** + *consumer* com `offsets.retention.minutes` alinhado, ou migrar para `groupId` fixo/manual partition assignment (`TopicPartition` via `ConsumerSeekAware`/atribuição direta em modo *broadcast* sem coordenação de grupo no broker) — eliminando completamente criação de consumer groups órfãos em escala HPA.
    - Opcionalmente adicionar reconciliação periódica leve (`APP_BOOTSTRAP_RECONCILE_INTERVAL_MS`, ex.: `60000ms` desabilitada por padrão local ou ativa em K8s) para proteger contra eventual perda rara de evento Kafka em partições recém-balanceadas.
  - **Identidade Downward API:**
    - `INSTANCE_ID`: priorizar `INSTANCE_ID` -> `POD_NAME` -> `HOSTNAME` -> `<engineKey>-<uuid8>`.
    - `hostAddress`: padronizar em ambos os runtimes priorizando `POD_IP` -> `InetAddress.getLocalHost().getHostAddress()`.
    - Capturar `nodeName` (`NODE_NAME`) e `podNamespace` (`POD_NAMESPACE`).
  - **Sinal `SHUTDOWN` no `@PreDestroy`:**
    - Publicar heartbeat final com `lifecycleState = "SHUTDOWN"` e timeout curto (`1000ms`) dentro de `try/catch` (`WARN`), nunca bloqueando o desligamento caso o Kafka esteja inacessível (`RN-008`).
- **Backend `control-plane`:**
  - `application.yml`: `server.shutdown: graceful`, `spring.lifecycle.timeout-per-shutdown-phase: 30s` e `management.endpoints.web.exposure.include: health,info,prometheus`.
  - `topology/`:
    - `HeartbeatJsonMapper`: aceitar campos opcionais `lifecycleState` (`RUNNING` default | `SHUTDOWN`), `nodeName` e `podNamespace`; valor inválido de `lifecycleState` -> DLT.
    - `HeartbeatIngestionService` / `MongoRuntimeInstanceRepositoryAdapter`: ao receber `SHUTDOWN`, executar remoção condicional monotônica (`_id == record.id() && lastHeartbeatAt <= incoming.timestamp`) em `runtime_instances` para impedir que um `SHUTDOWN` atrasado remova uma instância já reiniciada com o mesmo `POD_NAME` (caso de `StatefulSet` ou reuso).
    - `RuntimeInstanceRecord`, `InstanceTopologyView`, `InstanceTopologyResponse`: adicionar campos opcionais `nodeName` e `podNamespace`.
  - `publication/` & `kiedmn/` Outbox Relays:
    - Adicionar campo `dispatch.claimUntil` (`Instant`) e `dispatch.claimOwner` (`String`) em `rule_snapshots` e `kie_snapshots`.
    - Substituir leitura simples por **`findAndModify` atômico** reivindicando apenas documentos com `status IN (PENDING, FAILED)` e `(claimUntil == null || claimUntil < now)`, definindo `claimUntil = now + 30s` — permitindo `2+` réplicas do `control-plane` sem disparo duplicado no Kafka.
- **Dockerfiles (`apps/backend/`):**
  - Atualizar `engine-runtime/Dockerfile`: adicionar `HEALTHCHECK` (alinhado ao `kie-engine-runtime/Dockerfile`), `JAVA_TOOL_OPTIONS` default (`-XX:MaxRAMPercentage=75.0 -XX:InitialRAMPercentage=50.0 -XX:+ExitOnOutOfMemoryError -Djava.io.tmpdir=/tmp`).
  - Atualizar `kie-engine-runtime/Dockerfile`: incluir mesmas flags JVM e `-Djava.io.tmpdir=/tmp`.
  - Criar `control-plane/Dockerfile`: multi-stage JDK 25 -> JRE 25 não-root, `HEALTHCHECK`, flags JVM container-aware e `-Djava.io.tmpdir=/tmp`.
- **Infraestrutura Kubernetes (`Produtos/plataforma-decisao/infra/k8s/`):**
  - `base/`:
    - `control-plane/`: `Deployment` (`replicas: 2`), `Service`, `ConfigMap`, `Secret` template, `PodDisruptionBudget` (`minAvailable: 1`), `topologySpreadConstraints`, `HPA`, `ServiceMonitor`.
    - `engine-runtime/`: template `Deployment` parametrizado por `ENGINE_KEY`, `Service`, `ConfigMap`, `HPA` (`minReplicas: 2`, `maxReplicas: 10`, CPU `70%`), `PodDisruptionBudget` (`minAvailable: 1`), `topologySpreadConstraints` (`kubernetes.io/hostname` e `topology.kubernetes.io/zone`), `podAntiAffinity` (`preferredDuringSchedulingIgnoredDuringExecution`), `startupProbe`, `readinessProbe`, `livenessProbe`, `lifecycle.preStop` (`sleep 10`), `securityContext` (`runAsNonRoot: true`, `allowPrivilegeEscalation: false`, `readOnlyRootFilesystem: true`, `capabilities.drop: [ALL]`, volume `emptyDir` em `/tmp`), `ServiceMonitor`.
    - `kie-engine-runtime/`: mesmo padrão endurecido com recursos ajustados para pré-compilação DMN (`requests: 512Mi/500m`, `limits: 1Gi/1000m`, `startupProbe.failureThreshold: 30`, `periodSeconds: 2`).
    - `frontend/`: `Deployment` + `Service` (Nginx servindo build estático Angular + proxy `/api` opcional ou `Ingress`).
  - `overlays/dev/` e `overlays/prod/` (Kustomize).
- **Frontend Angular (`apps/frontend/src/app/features/topology/`):**
  - Campos opcionais `nodeName?: string | null` e `podNamespace?: string | null` em `InstanceTopologyResponse`.
  - Exibição discreta de `nodeName` (ex.: tooltip ou subtítulo abaixo de `hostAddress` quando preenchido) em `EngineTopologyGroupCardComponent` e nas seções de detalhe, mantendo `OnPush`, `0` diretivas legadas e bundle inicial `< 310 kB`.

### 2.2 Contratos REST (OpenAPI)

| Método e Rota | Serviço | Contrato / Evolução | Erros (`ProblemDetail`) | Idempotência |
| :--- | :--- | :--- | :--- | :--- |
| `GET /actuator/health/liveness` | Todos os 3 | `200 OK` (`{"status":"UP"}`) isolado de dependências externas. | `503` apenas se JVM/container falhar | Sim (`GET`) |
| `GET /actuator/health/readiness` | `engine-runtime` / `kie-engine-runtime` | `200 OK` somente após bootstrap/snapshot (conforme `APP_READINESS_REQUIRE_SNAPSHOT`); `503 OUT_OF_SERVICE` antes disso. | `503` antes de pronto | Sim (`GET`) |
| `GET /actuator/prometheus` | `control-plane` *(novo)* + runtimes | Exposição de métricas Micrometer para `ServiceMonitor`. | — | Sim (`GET`) |
| `GET /api/v1/topology`, `/engines/{k}/instances`, `/kie-engines/{k}/instances` | `control-plane` | Campos aditivos opcionais `nodeName` e `podNamespace` por instância. | Inalterados | Sim (`GET`) |
| `GET /api/v1/runtime/info` | `engine-runtime` / `kie-engine-runtime` | Campos aditivos opcionais `nodeName` e `podNamespace`. | Inalterados | Sim (`GET`) |

### 2.3 Mensageria Kafka (KRaft)
- **Tópico reutilizado:** `plataforma-decisao.runtime.heartbeat.v1` (DLT: `plataforma-decisao.runtime.heartbeat.v1-dlt`).
- **Evolução `BACKWARD-compatible` do payload (Envelope `1.0`):**
  - Novos campos opcionais: `lifecycleState` (`"RUNNING"` default | `"SHUTDOWN"`), `nodeName` (`String` nullable), `podNamespace` (`String` nullable).
- **Consumer de snapshots nos runtimes:**
  - Garantir `assign`/atribuição confirmada antes do bootstrap HTTP e eliminar criação cumulativa de *consumer groups* órfãos no broker.
- **Falha / DLT:** `lifecycleState` desconhecido é rejeitado para DLT; falha de envio do `SHUTDOWN` é apenas `WARN` (`RN-008`).

### 2.4 Modelagem MongoDB (`plataforma_decisao_db`)
- **`runtime_instances`:**
  - Novos campos opcionais: `nodeName` (`String` nullable), `podNamespace` (`String` nullable).
  - Operação adicional: `deleteIfNotNewer(id, shutdownTimestamp)` com critério `_id == id && lastHeartbeatAt <= shutdownTimestamp`.
- **`rule_snapshots` e `kie_snapshots`:**
  - Novos campos em `dispatch`: `claimUntil` (`Instant` UTC nullable) e `claimOwner` (`String` nullable).
  - Índice composto auxiliar para *claim* de outbox: `{ "dispatch.status": 1, "dispatch.claimUntil": 1, "dispatch.nextAttemptAt": 1 }`.

### 2.5 Impacto Frontend Angular 22+
- **Rotas:** nenhuma nova rota.
- **Model/UI:** adicionar `nodeName?`/`podNamespace?` opcionais em `topology.model.ts` e exibir `nodeName` junto ao `hostAddress` (quando disponível) em `EngineTopologyGroupCardComponent`, `EngineDetailPageComponent` e `KieEngineDetailPageComponent`, garantindo que a remoção de pods via `SHUTDOWN` desapareça corretamente no próximo refresh sem estado fantasma.
- **Acessibilidade e Performance:** `ChangeDetectionStrategy.OnPush`, `0` diretivas legadas, `aria-label` claro e bundle inicial `< 310 kB`.

### 2.6 Requisitos Não Funcionais (Segurança, Performance, Observabilidade)
- **Zero-Downtime & Multi-AZ:** `maxUnavailable: 0` ou `PodDisruptionBudget minAvailable: 1`, `topologySpreadConstraints` (`hostname` + `zone`) com `whenUnsatisfiable: ScheduleAnyway`/`DoNotSchedule` conforme overlay (`dev`/`prod`), `terminationGracePeriodSeconds: 45` (`preStop` `10s` + Spring graceful `30s` + margem `5s`).
- **Segurança em Container:** `runAsNonRoot: true`, `runAsUser: 10001`, `readOnlyRootFilesystem: true`, `allowPrivilegeEscalation: false`, `capabilities.drop: [ALL]`, `seccompProfile: RuntimeDefault`, `emptyDir` apenas em `/tmp`.
- **Resiliência JVM:** `-XX:MaxRAMPercentage=75.0 -XX:InitialRAMPercentage=50.0 -XX:+ExitOnOutOfMemoryError -Djava.io.tmpdir=/tmp` evitando *OOMKilled* silencioso e heap subdimensionado.
- **Observabilidade:** `/actuator/prometheus` nos 3 serviços + `ServiceMonitor` + visibilidade de `nodeName` na topologia.

### 2.7 Decomposição em Tarefas Técnicas
- [x] **T1 — Probes, *Graceful Shutdown*, Downward API & `SHUTDOWN` (`engine-runtime` + `kie-engine-runtime`):** Implementar `SnapshotReadinessHealthIndicator` / `KieSnapshotReadinessHealthIndicator`, grupos `liveness`/`readiness`, `server.shutdown: graceful`, resolução de `POD_NAME`/`POD_IP`/`NODE_NAME`/`POD_NAMESPACE` e emissão `@PreDestroy` de `lifecycleState = SHUTDOWN` (timeout `1000ms`, `RN-008`).
- [x] **T2 — Fan-out Kafka sem Consumer Groups Órfãos & Reconciliação:** Garantir ordenação determinística pós-atribuição de partições (`ConsumerStartedEvent` + `ApplicationReadyEvent`, `isBootstrapCompleted()` retornando `true` quando `app.bootstrap.enabled=false`) e documentar trade-off de `offsets.retention.minutes` no `ADR-0004`.
- [x] **T3 — Control Plane HA (Outbox Lease + `SHUTDOWN` + Prometheus):** Implementar *claim* atômico `findAndModify` em `rule_snapshots` e `kie_snapshots` (com novos índices `*_outbox_pending_claim`), suporte a `lifecycleState=SHUTDOWN` (delete monotônico) e `nodeName`/`podNamespace` em `topology/`, `server.shutdown: graceful` e exposição de `/actuator/prometheus`.
- [x] **T4 — Hardening de Dockerfiles:** Atualizar `engine-runtime/Dockerfile` e `kie-engine-runtime/Dockerfile` e criar `control-plane/Dockerfile` com usuário não-root (`UID/GID 10001`), `HEALTHCHECK` readiness, flags JVM cgroup e compatibilidade `readOnlyRootFilesystem`.
- [x] **T5 — Manifestos Kubernetes (Kustomize):** Criar `Produtos/plataforma-decisao/infra/k8s/base/` (`control-plane`, `engine-runtime`, `kie-engine-runtime`, `frontend`) e `overlays/{dev,prod}` com `Deployment`, `Service`, `HPA`, `PodDisruptionBudget`, `topologySpreadConstraints`, `podAntiAffinity`, `probes`, `preStop`, `securityContext` e `ServiceMonitor`.
- [x] **T6 — Frontend Angular & Validação de Qualidade:** Exibir `nodeName` opcional na topologia; testes unitários, PITest `>= 80%`, Testcontainers (`mongo:8` + `apache/kafka:4.2.2` validando *claim* concorrente do Outbox e delete monotônico `SHUTDOWN`), Vitest/StrykerJS `>= 75%`, validação `kubectl kustomize` + `docker build` dos 3 serviços.
- [x] **T7 — Documentação & `ADR-0004`:** Criar `ADR-0004`, atualizar contratos REST, `README.md`, `CHANGELOG.md`, promover `RN-018` para `ativa`, atualizar `EP-005`, mover `US-017` para `concluidas/` e atualizar `estado-sessao.md`.

---

## Camada 3 — Qualidade e Casos de Teste BDD (`garantir-qualidade`)

### 3.1 Cenários BDD (Gherkin)

```gherkin
Funcionalidade: Prontidão Kubernetes multi-nó e alta disponibilidade

  Cenário: CT-01 - Readiness bloqueia tráfego antes do bootstrap/snapshot e liveness permanece independente (RN-008, RN-018)
    Dado que um runtime inicia com "app.readiness.require-snapshot=true"
    Quando o bootstrap inicial ainda não concluiu ou nenhum snapshot está carregado
    Então GET /actuator/health/readiness retorna 503 OUT_OF_SERVICE
    E GET /actuator/health/liveness continua retornando 200 UP
    Quando um snapshot válido é carregado e compilado em memória
    Então GET /actuator/health/readiness retorna 200 UP

  Cenário: CT-02 - Graceful shutdown e configuração de drenagem em voo (RN-018)
    Dado que os 3 serviços (control-plane, engine-runtime e kie-engine-runtime) estão configurados para Kubernetes
    Quando inspecionamos application.yml e os manifestos K8s
    Então "server.shutdown=graceful" e "timeout-per-shutdown-phase=30s" estão habilitados
    E os manifestos definem "preStop" com "sleep 10" e "terminationGracePeriodSeconds: 45"

  Cenário: CT-03 - Evento SHUTDOWN remove instância monotonicamente sem falso alerta OFFLINE (RN-010, RN-018)
    Dado que a instância "kie-credito-pod-1" está registrada com lastHeartbeatAt = T2
    Quando chega um evento "lifecycleState": "SHUTDOWN" atrasado com timestamp = T1 (< T2)
    Então o evento atrasado é ignorado e a instância permanece na topologia
    Quando chega um evento "lifecycleState": "SHUTDOWN" atual com timestamp = T3 (>= T2)
    Então a instância é removida de runtime_instances sem aparecer como OFFLINE

  Cenário: CT-04 - Rejeição DLT para lifecycleState inválido e compatibilidade com eventos legados
    Dado que o Control Plane consome eventos de heartbeat do Kafka
    Quando recebe um evento sem "lifecycleState"
    Então assume "RUNNING" e faz upsert monotônico normalmente
    Quando recebe um evento com "lifecycleState": "INVALIDO"
    Então encaminha o evento imediatamente ao DLT

  Cenário: CT-05 - Identidade Downward API padronizada (POD_NAME, POD_IP, NODE_NAME, POD_NAMESPACE)
    Dado que o pod define as variáveis POD_NAME, POD_IP, NODE_NAME e POD_NAMESPACE
    Quando o runtime (NATIVE ou APACHE_KIE_DMN) inicializa e emite heartbeat
    Então reporta instanceId = POD_NAME, hostAddress = POD_IP, nodeName = NODE_NAME e podNamespace = POD_NAMESPACE
    E a topologia no Control Plane e no Portal expõe nodeName quando preenchido

  Cenário: CT-06 - Claim atômico distribuído nos Outbox Relays do Control Plane multi-réplica (RN-018)
    Dado que há um snapshot PENDING em rule_snapshots ou kie_snapshots
    Quando duas réplicas do Control Plane executam findPendingForRelay simultaneamente
    Então apenas uma réplica reivindica o documento com lease claimUntil = now + 30s
    E a segunda réplica não seleciona o mesmo documento enquanto o lease não expirar

  Cenário: CT-07 - Imagens container endurecidas e /actuator/prometheus exposto nos 3 serviços
    Dado os Dockerfiles de control-plane, engine-runtime e kie-engine-runtime
    Quando são construídos via docker build
    Então rodam com usuário não-root, HEALTHCHECK, JAVA_TOOL_OPTIONS para cgroups (-XX:MaxRAMPercentage=75.0, ExitOnOutOfMemoryError, -Djava.io.tmpdir=/tmp)
    E os 3 serviços expõem /actuator/prometheus

  Cenário: CT-08 - Manifestos Kustomize multi-nó completos e válidos (RN-018)
    Dado o diretório "Produtos/plataforma-decisao/infra/k8s/"
    Quando inspecionamos base/ e overlays/{dev,prod}/
    Então existem Deployment, Service, HPA, PodDisruptionBudget, topologySpreadConstraints, podAntiAffinity, securityContext (readOnlyRootFilesystem) e ServiceMonitor
```

### 3.2 Matriz de Rastreabilidade

| Regra (`RN`) | Critério (`CA`) | Caso BDD (`CT`) | Camada de Teste Automatizado |
| :--- | :--- | :--- | :--- |
| `RN-008`, `RN-015`, `RN-018` | `CA-01` | `CT-01` | Unitário (`SnapshotReadinessHealthIndicatorTest`, `KieSnapshotReadinessHealthIndicatorTest`) |
| `RN-018` | `CA-02` | `CT-02` | Revisão de `application.yml` + validação Kustomize |
| `RN-010`, `RN-018` | `CA-03` | `CT-03` | Unitário (`HeartbeatEmissionServiceTest`, `KieHeartbeatEmissionServiceTest`, `HeartbeatIngestionServiceTest`) + IT (`TopologyControlPlaneIT`) |
| `RN-016`, `RN-018` | `CA-03` | `CT-04` | Unitário (`HeartbeatJsonMapperTest`) + IT (`TopologyControlPlaneIT`) |
| `RN-016`, `RN-018` | `CA-05` | `CT-05` | Unitário (`RuntimeIdentityTest`, `KieRuntimeIdentityTest`) + Vitest (`engine-topology-group-card.component.spec.ts`) |
| `RN-018` | `CA-05` | `CT-06` | IT Testcontainers (`RulePublicationControlPlaneIT`, `KieDmnPublicationControlPlaneIT`) |
| `RN-018` | `CA-06` | `CT-07` | `docker build` nos 3 Dockerfiles + verificação YAML |
| `RN-018` | `CA-06` | `CT-08` | Validação sintática YAML / `kubectl kustomize` |

### 3.3 Alvos de Qualidade e Mutação
- **Testes Unitários & Mutação:** PITest (`>= 80%`) nos 4 módulos Java e StrykerJS (`>= 75%`) nos componentes Angular alterados.
- **Integração & Infra:** Testcontainers (`mongo:8` + `apache/kafka:4.2.2`), `docker build` dos 3 serviços e validação de manifestos Kubernetes.

---

## Camada 4 — Registro de Entrega e Sincronização (`escrever-documentacao`)

### 4.1 Checklist Definition of Done (DoD)
- [x] Código, Dockerfiles e manifestos Kustomize implementados segundo padrões do Cofre
- [x] Testes unitários, mutação (PITest/Stryker) e Testcontainers verdes
- [x] `docker build` e renderização Kustomize validados
- [x] `ADR-0004`, `CHANGELOG.md`, contratos REST e documentos do projeto sincronizados

### 4.2 Evidências e Documentos Atualizados
- **Comandos executados / Scores:**
  - Pureza hexagonal: `HEXAGONAL_PURITY_OK (0 forbidden imports)`.
  - Maven verify (`mongo:8` + `apache/kafka:4.2.2`): **`370/370`** (`56` `decision-core`, `201`+`20` ITs `control-plane`, `46`+`1` IT `engine-runtime`, `45`+`1` IT `kie-engine-runtime`).
  - PITest: `decision-core` **`83%`** (`250/301`, linha `95%`), `control-plane` **`85%`** (`551/652`, linha `99%`), `engine-runtime` **`80%`** (`78/98`, linha `99%`), `kie-engine-runtime` **`82%`** (`106/129`, linha `99%`).
  - Docker builds (`UID/GID 10001`): `control-plane/Dockerfile`, `engine-runtime/Dockerfile` e `kie-engine-runtime/Dockerfile` -> **`DOCKER_BUILDS_OK`** (imagens `:verify` removidas).
  - Kustomize: `kubectl kustomize overlays/dev` (`DEV_EXIT=0`) e `overlays/prod` (`PROD_EXIT=0`).
  - Frontend: Vitest **`62/62` (`151/151`)**, `ng build` **`295.05 kB`** inicial, StrykerJS focado **`94.12%`** (`100.00%` cobertos), Playwright mock E2E **`15/15` (`35.1s`)**.
  - Validação ao vivo: `:8080/actuator/health/readiness` `UP`, `:8094/actuator/health/readiness` `UP` (`APP_READINESS_REQUIRE_SNAPSHOT=true`), `:8080/actuator/prometheus` `200 OK` (`plataforma_decisao_executions_last_minute`).
- **Arquivos atualizados no Projeto / Cofre:** [ADR-0004](../../contexto/adrs/ADR-0004-prontidao-kubernetes-multi-no.md), [infra/k8s/README.md](../../infra/k8s/README.md), [regras-negocio.md](../../contexto/regras-negocio.md) (`RN-018` -> `ativa`), [EP-005](../../contexto/epicos/EP-005-prontidao-kubernetes-alta-disponibilidade.md), [contratos-rest-control-plane.md](../../docs/contratos-rest-control-plane.md), [contratos-rest-engine-runtime.md](../../docs/contratos-rest-engine-runtime.md), [contratos-rest-kie-engine-runtime.md](../../docs/contratos-rest-kie-engine-runtime.md), [CHANGELOG.md](../../CHANGELOG.md), [README.md](../../README.md), [apps/backend/README.md](../../apps/backend/README.md), [apps/frontend/README.md](../../apps/frontend/README.md) e [estado-sessao.md](../../contexto/estado-sessao.md).
