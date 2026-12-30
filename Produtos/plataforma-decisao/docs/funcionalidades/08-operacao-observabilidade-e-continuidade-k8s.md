---
tipo: documentacao-capacidade
camada: docs-produto
projeto: plataforma-decisao
status: ativo
atualizado_em: 2026-12-30
epicos: [EP-002, EP-003, EP-004, EP-005, EP-010, EP-011]
historias: [US-006, US-014, US-016, US-017, US-031, US-032, US-033, US-034, US-035]
regras_negocio: [RN-008, RN-010, RN-016, RN-017, RN-018]
adrs: [ADR-0001, ADR-0002, ADR-0003, ADR-0004]
tags: [funcionalidades, portal, topologia, heartbeat, kubernetes, ha, continuidade, kind, evidencias, prometheus]
---

# 8. Operação por Tarefa, Observabilidade e Continuidade Kubernetes Multi-Nó

---

## 1. Visão Geral e Escopo da Capacidade

Sustenta a operação diária e a alta disponibilidade em produção da plataforma: **Portal Único organizado por tarefa**, **Topologia reativa com telemetria de `60s`**, **conciliação de rodadas de carga HTTP/Kafka**, **prontidão Kubernetes multi-nó (`RN-018`)**, **ensaio automatizado de continuidade em Kind** e **consulta local de evidências**.

- **Personas atendidas:** Engenheiro de Plataforma / SRE (`PER-02`) e Operadores de Negócio (`PER-01`).
- **Módulos envolvidos:** `decision-core` (`observability`), `engine-runtime` (`heartbeat`), `kie-engine-runtime` (`heartbeat`), `control-plane` (`topology`), `infra/k8s/`, `e2e-suite/continuidade-kind.mjs`, `demo-4-motores/` e Portal Angular (`/overview`, `/topology`, `/continuity`, `/evidence`).

---

## 2. Fluxo Arquitetural

```mermaid
flowchart LR
    RT["Runtimes (K8s / Compose)<br/>SlidingWindowCounter 60s · @PreDestroy"] -->|"runtime.heartbeat.v1<br/>(10s + pós-reload + SHUTDOWN)"| K["Apache Kafka 4.2.2"]
    K -->|"Consumer topology<br/>(DLT para inválidos)"| CP["Control Plane: topology<br/>(ONLINE/OFFLINE 30s · OUT_OF_SYNC)"]
    CP --> DB[("runtime_instances<br/>(Upsert monotônico · TTL 24h)")]
    CP --> Prom["Prometheus / Grafana<br/>(/actuator/prometheus)"]
    UI["Portal Angular (/overview ·<br/>/topology · /continuity · /evidence)"] -->|"GET /api/v1/topology"| CP
    Demo["Demo 4x50 TPS (DemoTracker<br/>+ rodada.mjs)"] -.->|"GET /demo/<id>"| UI
```

---

## 3. Detalhamento das Funcionalidades

### 3.1 Portal Único Organizado por Tarefa (`/overview`) (`US-035`, `EP-011`)

Interface web construída em **Angular 22.3.0** (Standalone Components, Zoneless Change Detection, Signals, `ChangeDetectionStrategy.OnPush` e `LOCALE_ID: 'pt-BR'`).

- **Rota inicial e navegação:** `/` redireciona para **`/overview`**, exibindo o endereço do servidor e o **seletor global de tenant** (persistido na sessão e limpando estado na troca para evitar mistura de contextos).
- **13 destinos agrupados em 4 áreas funcionais:**

| Área | Destinos |
| :--- | :--- |
| **Operação** | Visão geral (`/overview`), Topologia (`/topology`), Continuidade (`/continuity`) |
| **Autoria** | Motores (`/engines`), Motores DMN KIE (`/kie-engines`), Conectores (`/connectors`), Modelos ML (`/ml-models`) |
| **Governança** | Aprovações (`/approvals`), Promoções (`/promotions`), Auditoria (`/audit`), Evidências (`/evidence`) |
| **Administração** | Tenants (`/tenants`), GitOps (`/gitops`) |

- **Visão geral priorizada:** ordena motores por **incidentes** (instâncias offline ou defasadas, contando uma única vez a instância em ambas as situações) e por volume.
- **Responsividade e acessibilidade:** menu lateral vira drawer no celular, testado em `320`, `390`, `768` e `1440 px`, com navegação por teclado e foco acessível. Os editores nativo e DMN permanecem isolados.

### 3.2 Topologia Operacional, Janela de `60s` e Conciliação de Rodadas (`/topology`) (`US-006`, `US-014`, `US-016`, `US-031`, `US-032`, `US-034`, `RN-010`, `RN-016`, `RN-017`)

Fornece visibilidade em tempo real de cada instância ativa, convergência de versões, vazão recente e resultados de rodadas de carga.

- **Emissão de Heartbeats (`HeartbeatScheduler` / `KieHeartbeatScheduler`):**
  - Disparo periódico (padrão `10s`) e **imediato após *hot-reload*** (`ImmediateHeartbeatOnReloadHook` / `ImmediateKieHeartbeatOnReloadHook`) acoplado ao hook de ativação de snapshot.
  - Falhas no envio geram apenas log `WARN` e nunca afetam `POST /api/v1/evaluate` (`RN-008`).
- **Persistência monotônica e cálculo em tempo de leitura (`RN-010`, `RN-016`):**
  - Upsert condicional em `runtime_instances` (`lastHeartbeatAt <= incoming.timestamp`) descartando eventos fora de ordem; índice **TTL `24h` (`86400s`)**.
  - Chave composta `(tenantId, engineType, engineKey)` diferenciando `NATIVE` e `APACHE_KIE_DMN`.
  - **Conectividade:** `ONLINE` se `lastHeartbeatAt >= now - 30s` (`TOPOLOGY_HEARTBEAT_TIMEOUT_SECONDS`); `OFFLINE` caso contrário.
  - **Sincronia:** `SYNCHRONIZED`, `OUT_OF_SYNC` (badge **`DEFASADA`**) ou `NO_PUBLISHED_VERSION`.
- **Telemetria de execuções no último minuto (`US-016`, `RN-017`):**
  - `SlidingWindowCounter` (`decision-core`): *ring buffer* circular de 60 buckets de 1 s (`AtomicLong` + `LongAdder`, **`O(1)` *lock-free***) no caminho crítico.
  - Exclui simulações do Sandbox e rejeições pré-avaliação (`400`/`413`/`422`/`503`) e execuções `SHADOW`.
  - Valores negativos são rejeitados para DLT; instâncias `OFFLINE` exibem **`0`** no Portal.
- **Investigação e filtros por URL (`/topology`):** aceita `motor`, `tipo`, `estado`, `sync`, `problemas`, `rodada` e `canal` na query string; permite pausar *auto-refresh* (timers limpos via `DestroyRef`) e exibe horário da última leitura.
- **Conciliação de Rodadas de Carga (`US-032`, `demo-4-motores/`):**
  - Durante a demo `4 × 50 TPS` ([demo-4-motores/README.md](../../demo-4-motores/README.md)), `DemoTracker.java` correlaciona decisões HTTP e Kafka por `requestId`/`correlationId` (incluindo falhas, ausências, duplicatas e `p95`/`p99` até a decisão), enquanto `rodada.mjs` expõe somente o agregado via proxy local `/demo/<id>`.
  - A janela móvel de `60s` (heartbeats) e os acumulados da rodada são recortes distintos; o usuário pode alternar entre HTTP e Kafka para ordenar pelo `p95`.
- **Métricas Prometheus (`GET /actuator/prometheus`):** gauges `plataforma_decisao_instances_online`, `offline`, `out_of_sync`, `instances_by_type`, `executions_last_minute` e métricas `plataforma_decisao_evaluations_*` / `plataforma_decisao_kie_*`.

### 3.3 Prontidão Kubernetes Multi-Nó e Alta Disponibilidade (`US-017`, `ADR-0004`, `RN-018`)

Elimina erros `502`/`503` em *rolling updates*, falsos alertas `OFFLINE` em *scale-down* e envios duplicados de Outbox em múltiplas réplicas do `control-plane`.

- **Probes independentes:**
  - `startupProbe` / `livenessProbe` → `/actuator/health/liveness` (`livenessState`, sem depender de Kafka/Control Plane/MongoDB transitório).
  - `readinessProbe` → `/actuator/health/readiness` (`readinessState,snapshotReadiness`), governado por `APP_READINESS_REQUIRE_SNAPSHOT` (`true` em `prod`, `false` em `dev`/local).
- **Graceful Shutdown + `SHUTDOWN` monotônico:**
  - `server.shutdown: graceful` (`30s`), `lifecycle.preStop: sleep 10` e `terminationGracePeriodSeconds: 45`.
  - No `@PreDestroy`, os runtimes emitem heartbeat com `lifecycleState = "SHUTDOWN"`; o `control-plane` executa remoção condicional monotônica (`_id == id && lastHeartbeatAt <= timestamp`) impedindo que um `SHUTDOWN` atrasado apague um pod recém-iniciado.
- **Identidade via Downward API:** `INSTANCE_ID` (fallback `POD_NAME` → `HOSTNAME`), `POD_IP`, `NODE_NAME` e `POD_NAMESPACE`.
- **Outbox HA no `control-plane` multi-réplica:** *claim* atômico via `mongoTemplate.findAndModify` (`claimUntil`/`claimOwner`, *lease* `30s`) apoiado pelos índices `idx_rule_snapshots_outbox_pending_claim` e `idx_kie_snapshots_outbox_pending_claim`.
- **Container Hardening & Kustomize ([infra/k8s/README.md](../../infra/k8s/README.md)):**
  - Dockerfiles multi-stage `eclipse-temurin:25-jdk` → `25-jre` para os 3 serviços backend (`UID/GID 10001`, `JAVA_TOOL_OPTIONS` *container-aware*, `HEALTHCHECK` readiness).
  - `securityContext`: `runAsNonRoot: true`, `allowPrivilegeEscalation: false`, `readOnlyRootFilesystem: true`, `capabilities.drop: ["ALL"]`, `seccompProfile: RuntimeDefault` e `emptyDir` apenas em `/tmp`.
  - `base/` + `overlays/{dev,prod}` com `maxUnavailable: 0`, `PodDisruptionBudget`, `HPA`, `topologySpreadConstraints`, `podAntiAffinity` e `ServiceMonitor` Prometheus.

### 3.4 Continuidade por Nó (`/continuity`), Ensaio Kind e Evidências (`/evidence`) (`US-033`, `US-035`)

Valida empiricamente em cluster Kubernetes local (Kind com múltiplos workers) o comportamento de propagação de versões e disponibilidade contínua.

- **Tela `/continuity`:** apresenta réplicas e nós distintos reportados em tempo real pelas instâncias `ONLINE`.
- **Ensaio automatizado (`node e2e-suite/continuidade-kind.mjs`, [continuidade-kind.md](../continuidade-kind.md)):**
  1. Provisiona namespace isolado, Kafka, MongoDB e `control-plane` sobre o contexto `kind-pd-cluster` (`>= 2` workers).
  2. Publica `v1` e `v2` medindo o tempo limite superior até a confirmação em cada pod (falha se `>= 5s`).
  3. Envia avaliações contínuas ao ClusterIP durante ***rolling update*** e durante **pausa de `10s` do Control Plane** (falha se houver qualquer erro ou `0` amostras).
  4. Grava `evidencias-revalidacao/<id>/continuidade.json` e remove os recursos temporários.
- **Tela `/evidence`:** lê localmente (no navegador, **sem upload para servidor**) arquivos `continuidade.json` de até **`2 MB`**, valida sua estrutura e exibe o resultado declarado pelo relatório. Sair da tela descarta os dados.

---

## 4. Referência Técnica Consolidada

### 4.1 Rotas do Portal e Endpoints REST

| Serviço | Rota | Descrição |
| :--- | :--- | :--- |
| Portal Angular (`:4200`) | `/overview` · `/topology` · `/continuity` · `/evidence` | Operação, incidentes, distribuição por nó e leitor local JSON |
| `control-plane` (`:8080`) | `GET /api/v1/topology?engineKey&engineType&status&syncStatus` | Visão consolidada `(engineType, engineKey)` + `totalExecutionsLastMinute` |
| `control-plane` (`:8080`) | `GET /api/v1/{engines\|kie-engines}/{engineKey}/instances` | Instâncias observadas do motor |
| Todos os serviços backend | `GET /actuator/health/{liveness,readiness}` · `/prometheus` | Probes Kubernetes independentes e métricas Micrometer |

### 4.2 Persistência, Tópicos Kafka e Variáveis

- **Coleção MongoDB:** `runtime_instances` (índice único `(engineType, engineKey, instanceId)`, TTL `86400s` / `24h`).
- **Tópico Kafka:** `plataforma-decisao.runtime.heartbeat.v1` (+ `-dlt`).
- **Variáveis-chave:** `TOPOLOGY_HEARTBEAT_TIMEOUT_SECONDS` (`30`), `TOPOLOGY_INSTANCE_TTL_SECONDS` (`86400`), `HEARTBEAT_ENABLED` (`true`), `HEARTBEAT_INTERVAL_MS` (`10000`), `SHUTDOWN_TIMEOUT` (`30s`), `APP_READINESS_REQUIRE_SNAPSHOT` (`true` em `prod` / `false` em `dev`), `POD_NAME`, `POD_IP`, `NODE_NAME`, `POD_NAMESPACE`.

---

## 5. Rastreabilidade e Navegação

- **Guias dedicados:** [portal.md](../portal.md), [continuidade-kind.md](../continuidade-kind.md), [infra/k8s/README.md](../../infra/k8s/README.md) e [demo-4-motores/README.md](../../demo-4-motores/README.md)
- **ADR:** [ADR-0004](../../contexto/adrs/ADR-0004-prontidao-kubernetes-multi-no.md)
- **Histórias:** [US-006](../../historias/concluidas/US-006-heartbeat-topologia-instancias-portal.md), [US-014](../../historias/concluidas/US-014-heartbeat-topologia-instancias-portal.md), [US-016](../../historias/concluidas/US-016-exibir-execucoes-ultimo-minuto-topologia-portal.md), [US-017](../../historias/concluidas/US-017-prontidao-kubernetes-multi-no-motores.md), [US-031](../../historias/concluidas/US-031-correlacao-kafka.md), [US-032](../../historias/concluidas/US-032-totais-da-rodada.md), [US-033](../../historias/concluidas/US-033-continuidade-kind.md), [US-034](../../historias/concluidas/US-034-topologia-operacional.md), [US-035](../../historias/concluidas/US-035-portal.md)
- **Navegação:** [← 7. Governança, Multi-Tenancy, Promoção & GitOps](./07-governanca-multitenancy-promocao-e-gitops.md) · [README principal](../../README.md)
