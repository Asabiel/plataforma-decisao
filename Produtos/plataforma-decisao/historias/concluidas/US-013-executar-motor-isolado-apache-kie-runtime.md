---
id: US-013
epico: EP-003
titulo: "Criar microsserviço isolado kie-engine-runtime (Apache KIE) com pré-compilação em hot-reload e avaliação REST"
status: concluida
prioridade: alta
regras_negocio: [RN-001, RN-006, RN-007, RN-008, RN-014, RN-015]
adrs: [ADR-0001, ADR-0002, ADR-0003]
atualizado_em: 2026-12-21
tags: [historia, apache-kie, dmn, kie-engine-runtime, kafka, hot-reload, rest, ep-003]
---

# US-013 — Criar microsserviço isolado `kie-engine-runtime` (Apache KIE) com pré-compilação em hot-reload e avaliação REST

> **História Evolutiva em 4 Camadas:** Consulte [quality-gates.md](../../../../vault/04-qualidade/quality-gates.md) para validar DoR e DoD.

---

## Camada 1 — Visão de Negócio (`criar-historia-negocio`)

### 1.1 Contexto e Valor de Negócio
Para executar decisões DMN em produção com **isolamento físico por motor** e **baixa latência síncrona**, a plataforma precisa de um novo microsserviço de Execution Plane dedicado ao Apache KIE (`kie-engine-runtime`), parametrizável por container via `ENGINE_KEY` e totalmente independente de banco de dados (`Zero MongoDB`, mantendo autonomia quando o Portal estiver offline).

Como a compilação de XML `.dmn` e expressões FEEL possui custo relevante de CPU (*cold start*), a arquitetura deve mitigar qualquer impacto na latência das aplicações consumidoras (`PER-03`) garantindo que **toda compilação DMN ocorra apenas na inicialização e no *hot-reload*** — nunca durante uma requisição síncrona de avaliação.

### 1.2 Narrativa da História
- **Como** Sistema Consumidor (`PER-03`) e Engenheiro de Plataforma (`PER-02`)
- **Quero** provisionar containers isolados baseados em Apache KIE DMN configurados apenas por `ENGINE_KEY`, recebendo versões publicadas em *hot-reload* com pré-compilação em memória e atendendo avaliações REST síncronas sem dependência de MongoDB
- **Para que** minhas aplicações consumam decisões DMN complexas (DRD, Scorecard, FEEL) com alta disponibilidade, autonomia offline e latência previsível de execução aquecida.

### 1.3 Regras de Negócio Vinculadas
*(Todas registradas em [regras-negocio.md](../../contexto/regras-negocio.md))*
- `RN-001`: `ENGINE_KEY` obrigatório em formato `kebab-case` (`3..64` caracteres), validado no startup com *fail-fast*.
- `RN-006`, `RN-007`: Execução exclusiva de snapshots `.dmn` publicados do próprio `ENGINE_KEY`, ignorando eventos de outros motores.
- `RN-008`: Autonomia total de avaliação síncrona em memória caso o Control Plane fique indisponível após a carga inicial.
- `RN-014`: Bloqueio de XML `> 512 KB`, proteção anti-XXE e validação estrutural DMN antes da compilação do snapshot.
- `RN-015` *(promovida para `ativa` na entrega)*: Verificação de SHA-256 e **pré-compilação do `DMNRuntime` fora do caminho de avaliação síncrona**, trocando a referência ativa de forma atômica e monotônica.

### 1.4 Critérios de Aceite de Negócio
- `CA-01` **Template configurável e zero MongoDB:** O novo módulo de runtime exige `ENGINE_KEY` válido (`kebab-case`) no startup, suporta `INSTANCE_ID` configurável, não possui dependências nem conexão com MongoDB e inicia saudável (`/actuator/health` `UP`) mesmo antes da primeira publicação, respondendo `503 ENGINE_NOT_READY` na avaliação até carregar um snapshot válido.
- `CA-02` **Bootstrap HTTP + Fan-out Kafka com pré-compilação:** No startup, busca a versão `latest` publicada do seu `ENGINE_KEY` no Control Plane (com retentativa em background se offline) e escuta em *fan-out* (`group.id` por instância) o tópico de publicações DMN. Ao receber um snapshot válido, valida `ENGINE_KEY` (`RN-007`), verifica integridade SHA-256, protege contra XXE, **pré-compila o modelo DMN em memória** e realiza troca atômica e estritamente monotônica (`incoming.version > activeVersion`) com cache idempotente de eventos.
- `CA-03` **Resiliência a mensagens inválidas (DLT):** Payloads malformados, XML com XXE, checksum SHA-256 divergente ou DMN não compilável são encaminhados ao Dead Letter Topic dedicado após política controlada, preservando intacta a versão ativa em memória sem degradar avaliações em curso.
- `CA-04` **Avaliação síncrona REST de alta previsibilidade:** `POST /api/v1/evaluate` avalia o mapa de entrada usando exclusivamente o modelo já pré-compilado em memória (permitindo opcionalmente selecionar `decisionNames` ou retornar todas as decisões finais do DRD), retornando `engineKey`, `engineType`, `ruleVersion`, `instanceId`, resultados por decisão, alertas/mensagens DMN e `evaluationTimeMs`; `GET /api/v1/runtime/info` expõe o snapshot ativo.
- `CA-05` **Autonomia offline (`RN-008`), LGPD e empacotamento:** Avaliações continuam retornando `200 OK` mesmo com Control Plane indisponível após carga inicial; payloads de entrada e saída nunca são gravados em logs; entrega inclui `Dockerfile` não-root com healthcheck e métricas Prometheus de versão ativa, avaliações, latência e tempo de compilação no reload.

### 1.5 Escopo, Fora de Escopo e Dependências
- **Inclui:**
  - Novo módulo backend isolado `apps/backend/kie-engine-runtime/` construído em Arquitetura Hexagonal com `kie-dmn-core` embarcado (sem starters Spring Boot legados).
  - Endpoints `/api/v1/evaluate` e `/api/v1/runtime/info`, consumer Kafka *fan-out* + DLT, bootstrap HTTP, autonomia offline, métricas e `Dockerfile`.
- **Não inclui (fora de escopo desta fatia):**
  - Emissão de heartbeats KIE e integração com painel de topologia (`US-014`).
  - Avaliação assíncrona via tópicos Kafka (`input.v1` -> `evaluated.v1`).
- **Diretriz de Mitigação:** utilizar `kie-dmn-core` puro em Java 25 / Spring Boot 4.2 compilando o `DMNRuntime` apenas na borda de carga/*hot-reload*, mantendo o caminho síncrono `/evaluate` livre de parsing XML e livre de I/O externo.
- **Dependências:** `US-012` (`Publicação Imutável DMN e Kafka`).

---

## Camada 2 — Refinamento Técnico / Engenharia de Software (`refinar-historia-tecnica`)

### 2.1 Análise de Impacto Arquitetural
- **Contexto / Módulos afetados:**
  - **Reactor Maven (`Produtos/plataforma-decisao/apps/backend/pom.xml`):** adicionar o `4º` módulo `<module>kie-engine-runtime</module>` ao lado de `decision-core`, `control-plane` e `engine-runtime` (`Java 25`, `Spring Boot 4.2.0`, `org.kie:kie-dmn-core:10.2.0` sem starters Kogito Spring Boot 3.x).
  - **Atenção crítica de build Docker do reactor:** ao adicionar `kie-engine-runtime` ao `pom.xml` pai, atualizar também `apps/backend/engine-runtime/Dockerfile` adicionando `COPY kie-engine-runtime/pom.xml kie-engine-runtime/pom.xml` antes do `dependency:go-offline`, garantindo que o build do container irmão `engine-runtime` não quebre ao resolver o reactor pai!
  - **Novo módulo isolado `apps/backend/kie-engine-runtime/` (Zero dependências MongoDB — verificado via `mvnw dependency:tree`):**
    - Dependências de runtime: `decision-core`, `org.kie:kie-dmn-core`, `spring-boot-starter-webmvc`, `spring-boot-starter-validation`, `spring-boot-starter-kafka`, `spring-boot-starter-actuator`, `micrometer-registry-prometheus`, `springdoc-openapi-starter-webmvc-ui`.
    - Pacote hexagonal `com.plataformadecisao.kieruntime.evaluation`:
      - `domain/model/`: `KieRuntimeIdentity`, `KieDmnSnapshotCandidate`, `CompiledKieSnapshotMetadata` (`engineKey`, `engineType`, `versionNumber`, `checksumSha256`, `modelNamespace`, `modelName`, `decisionNames`, `compilationTimeMs`, `loadedAt`), `KieEvaluationCommand`, `KieDecisionOutcome`, `KieMessageOutcome`, `KieEvaluationOutcome`, `SnapshotApplyResult` (`APPLIED`, `IGNORED_OTHER_ENGINE`, `IGNORED_DUPLICATE_EVENT`, `IGNORED_STALE_VERSION`).
      - `domain/exception/`: `KieEngineNotReadyException` (`503`), `KieSnapshotIntegrityException` (SHA-256 divergente), `KieSnapshotSecurityException` (`XXE`/tamanho `> 512 KB`), `KieSnapshotCompilationException` (XML/FEEL inválido).
      - `domain/port/in/`: `EvaluateKieDmnUseCase`, `ApplyKieSnapshotUseCase`, `GetKieRuntimeInfoUseCase`.
      - `domain/port/out/`: `CompiledKieSnapshotStorePort`, `KieDmnCompilerPort`, `CompiledKieDmnEvaluatorPort`, `ControlPlaneKieSnapshotClientPort`, **`KieSnapshotActivatedHookPort`** (gancho no-op por padrão pronto para acoplar o heartbeat imediato na `US-014`).
      - `application/service/`:
        - `KieSnapshotLifecycleService`: filtra `engineKey == ENGINE_KEY` (`RN-007`), verifica `eventId` no cache LRU (`1.000`), valida versão estritamente crescente (`versionNumber > activeVersion`), valida `DmnSnapshotChecksum.computeSha256(dmnXml)` (`decision-core`), executa pré-compilação via `KieDmnCompilerPort` **antes** da troca atômica e dispara `KieSnapshotActivatedHookPort`.
        - `KieRuntimeEvaluationService`: lê snapshot já compilado de forma *lock-free*, lança `KieEngineNotReadyException` se ainda não carregado, avalia via `CompiledKieDmnEvaluatorPort` sem parsing XML nem I/O externo (`RN-015`) e registra métricas/latência `evaluationTimeMs`.
      - `adapter/out/kie/`:
        - `KieDmnCompilerAdapter`: aplica validação UTF-8 `<= 512 KB`, parser XML endurecido anti-XXE (`DISALLOW_DOCTYPE_DECL`, sem entidades externas `RN-014`), compila via `DMNRuntimeBuilder.fromDefaults()` medindo `compilationTimeMs` e retorna objeto imutável de infraestrutura `CompiledKieHandle(metadata, DMNRuntime, DMNModel)` implementando interface opaca mantida em memória.
        - `CompiledKieDmnEvaluatorAdapter`: normaliza números do `input` recursivamente para `BigDecimal`, avalia `evaluateAll` ou `evaluateByName` (conforme `decisionNames`) sobre `CompiledKieHandle` pré-aquecido e converte `TemporalAccessor`/`TemporalAmount` para ISO `.toString()` (compatibilidade com Jackson 3 `tools.jackson.*`).
      - `adapter/out/memory/`: `InMemoryAtomicKieSnapshotStore` (`AtomicReference<CompiledKieHandle>` + LRU `LinkedHashMap` sincronizada com capacidade `1.000` `eventId`s e guarda atômica monotônica).
      - `adapter/out/http/`: `ControlPlaneKieRestClientAdapter` (`RestClient` chamando `GET {CONTROL_PLANE_URL}/api/v1/kie-engines/{ENGINE_KEY}/versions/latest`).
      - `adapter/in/messaging/`: `KieRulePublishedKafkaListener`, `KieRulePublishedJsonMapper`.
      - `adapter/in/web/`: `KieEvaluationController`, `KieRuntimeGlobalExceptionHandler` (`ProblemDetail` RFC 9457), `CorrelationIdFilter`, `PayloadSizeLimitFilter` (`65.536` bytes / `64 KB`), DTOs.
      - `config/`: `KieRuntimeProperties`, `KieRuntimeStartupBootstrap`, `KafkaKieRuntimeConfig`, `KieRuntimeHealthIndicator` (`kieRuntime`), `KieRuntimeBeanConfig`.
- **Decisões Arquiteturais / ADRs:** Nenhuma nova ADR necessária; materializa diretamente a diretriz de [ADR-0003](../../contexto/adrs/ADR-0003-motor-apache-kie-dmn.md) (seção 3 — novo `kie-engine-runtime` com `kie-dmn-core:10.2.0` puro e pré-compilação em *hot-reload*) e [ADR-0002](../../contexto/adrs/ADR-0002-modelo-regras-outbox-fanout-runtime.md) (fan-out + DLT + autonomia offline).

### 2.2 Contratos REST (OpenAPI)
*(Cabeçalho `X-Correlation-Id` aceito/gerado pelo `CorrelationIdFilter` em todas as rotas; espelha a ergonomia do Sandbox DMN `US-011` para paridade Portal <-> Runtime)*

| Método e Rota | Request DTO | Response (`2xx`) | Erros (`ProblemDetail` — RFC 9457) | Idempotência |
| :--- | :--- | :--- | :--- | :--- |
| `POST /api/v1/evaluate` | `EvaluateKieDmnRequest` (max `65.536` bytes / `64 KB`) | `200 OK` + `EvaluateKieDmnResponse` | `400` (`VALIDATION_ERROR`: JSON inválido, `input` nulo/ausente ou corpo `> 64 KB`), `503` (`ENGINE_NOT_READY`), `500` (`INTERNAL_ERROR`) | N/A (leitura/avaliação pura) |
| `GET /api/v1/runtime/info` | — | `200 OK` + `KieRuntimeInfoResponse` | `500` (`INTERNAL_ERROR`) | Sim (`GET`) |
| `GET /actuator/health` | — | `200 OK` (`status: "UP"` mesmo sem snapshot, componente `kieRuntime`) | `503` se falha real da JVM/container | Sim (`GET`) |
| `GET /actuator/prometheus` | — | `200 OK` (`text/plain` Prometheus) | — | Sim (`GET`) |

**Exemplos de Payloads JSON (`POST /api/v1/evaluate` e `GET /api/v1/runtime/info`):**

```json
// Request: POST http://localhost:8091/api/v1/evaluate
{
  "input": {
    "idade": 34,
    "rendaMensal": 8500.00,
    "relacionamentoMeses": 48,
    "produtosAtivos": ["CONTA_CORRENTE", "CARTAO"]
  },
  "decisionNames": []
}
```

```json
// Response: 200 OK (EvaluateKieDmnResponse)
{
  "engineKey": "credito-scorecard-dmn",
  "engineType": "APACHE_KIE_DMN",
  "ruleVersion": 2,
  "instanceId": "kie-credito-1",
  "modelNamespace": "https://plataforma-decisao.local/dmn/credito-scorecard-dmn",
  "modelName": "CreditoScorecardDRD",
  "hasErrors": false,
  "evaluationTimeMs": 0.482,
  "outputs": {
    "PontuacaoPerfil": 650,
    "BonusRelacionamento": 150,
    "DecisaoCreditoFinal": "APROVADO"
  },
  "decisions": [
    { "decisionId": "_dec_perfil", "decisionName": "PontuacaoPerfil", "status": "SUCCEEDED", "result": 650, "messages": [] },
    { "decisionId": "_dec_bonus", "decisionName": "BonusRelacionamento", "status": "SUCCEEDED", "result": 150, "messages": [] },
    { "decisionId": "_dec_final", "decisionName": "DecisaoCreditoFinal", "status": "SUCCEEDED", "result": "APROVADO", "messages": [] }
  ],
  "messages": []
}
```

```json
// Response: 200 OK (GET /api/v1/runtime/info)
{
  "engineKey": "credito-scorecard-dmn",
  "engineType": "APACHE_KIE_DMN",
  "instanceId": "kie-credito-1",
  "snapshotLoaded": true,
  "activeVersion": 2,
  "checksumSha256": "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
  "modelNamespace": "https://plataforma-decisao.local/dmn/credito-scorecard-dmn",
  "modelName": "CreditoScorecardDRD",
  "decisionCount": 3,
  "compilationTimeMs": 142.35,
  "loadedAt": "2026-11-22T22:20:05Z",
  "startedAt": "2026-11-22T22:20:01Z"
}
```

**Variáveis de Ambiente Configuráveis (espelhando `engine-runtime` com namespace KIE dedicado):**

| Variável | Obrigatória | Padrão | Descrição |
| :--- | :--- | :--- | :--- |
| `ENGINE_KEY` | **Sim** (fail-fast `RN-001`) | `""` (`credito-scorecard-dmn` no perfil `local`) | Chave `kebab-case` (`3..64`) do motor DMN executado por esta instância. |
| `INSTANCE_ID` | Não | `<ENGINE_KEY>-<uuid8>` | Identificador da réplica (usado no `group.id` fan-out e logs). |
| `SERVER_PORT` | Não | `8081` | Porta HTTP interna do container (mapeada no host como `:8091+` no Compose `US-014`). |
| `CONTROL_PLANE_URL` | Não | `http://localhost:8080` | Base URL do Control Plane para bootstrap HTTP (`/versions/latest`). |
| `CONTROL_PLANE_CONNECT_TIMEOUT_MS` / `READ_TIMEOUT_MS` | Não | `2000` / `3000` | Timeouts HTTP de bootstrap inicial. |
| `APP_BOOTSTRAP_ENABLED` / `RETRY_BACKOFF_MS` | Não | `true` / `5000` | Retentativa em background caso Control Plane esteja offline no startup. |
| `KAFKA_BOOTSTRAP_SERVERS` | Não | `localhost:9092` | Endereço do broker Apache Kafka 4.x KRaft. |
| `APP_KAFKA_TOPICS_KIE_RULES_PUBLISHED` | Não | `plataforma-decisao.kie.rules.published.v1` | Tópico dedicado de publicações DMN. |
| `APP_KAFKA_TOPICS_KIE_RULES_PUBLISHED_DLT` | Não | `plataforma-decisao.kie.rules.published.v1-dlt` | Dead Letter Topic para envelopes DMN corrompidos/inseguros. |
| `APP_KAFKA_CONSUMER_GROUP_PREFIX` | Não | `plataforma-decisao.kie-engine-runtime` | Prefixo do `group.id` fan-out (`<prefix>.<ENGINE_KEY>.<INSTANCE_ID>`). |

### 2.3 Mensageria Kafka (KRaft)
- **Tópicos produzidos:** Apenas encaminhamento de erro para `${APP_KAFKA_TOPICS_KIE_RULES_PUBLISHED_DLT:plataforma-decisao.kie.rules.published.v1-dlt}` *(emissão de heartbeats entra na `US-014`)*.
- **Tópicos consumidos:** `${APP_KAFKA_TOPICS_KIE_RULES_PUBLISHED:plataforma-decisao.kie.rules.published.v1}` com fan-out group `${APP_KAFKA_CONSUMER_GROUP_PREFIX}.${ENGINE_KEY}.${INSTANCE_ID}`, `auto-offset-reset=latest`, `enable-auto-commit=false`, `ack-mode=record`.
- **Partition Key:** `engineKey` (`RN-007` no produtor da `US-012`).
- **Estratégia de Retry / DLT:** `DefaultErrorHandler` com `DeadLetterPublishingRecoverer` para `plataforma-decisao.kie.rules.published.v1-dlt`, `ExponentialBackOff` (`1000ms`, multiplicador `2.0`, `3` tentativas) e exclusão imediata de retry (envio direto à DLT, preservando integralmente o snapshot ativo em memória) para exceções permanentes: `KieSnapshotDeserializationException`, `KieSnapshotIntegrityException`, `KieSnapshotSecurityException`, `KieSnapshotCompilationException`, `InvalidEngineKeyException`, `IllegalArgumentException`.
- **Idempotência:** Sem MongoDB — filtro `payload.engineKey == ENGINE_KEY` (`RN-007`), cache LRU em memória de `1.000` `eventId`s e troca atômica em `AtomicReference` condicionada a `candidate.versionNumber > active.versionNumber`.

### 2.4 Modelagem MongoDB
- `N/A` — **Zero MongoDB** (`RN-008`, `ADR-0001`, `ADR-0003`). Nenhuma dependência de driver ou Spring Data MongoDB no `pom.xml`.

### 2.5 Impacto Frontend Angular 22+
- `N/A` — Escopo exclusivo do novo microsserviço de Execution Plane (`US-014` integra heartbeat/topologia no Portal e `US-015` executa suíte E2E contra as portas `:8091+`).

### 2.6 Requisitos Não Funcionais (Segurança, Performance, Observabilidade)
- **Segurança & Validação:** Fail-fast no startup se `ENGINE_KEY` for nulo ou violar `EngineKey` (`RN-001`); bloqueio XXE (`<!DOCTYPE`, `<!ENTITY`, JAXP endurecido) + limite de `512 KB` UTF-8 + verificação SHA-256 (`DmnSnapshotChecksum`) na borda de carga/compilação (`RN-014`); teto de `64 KB` (`PayloadSizeLimitFilter`) no corpo de `POST /api/v1/evaluate`; usuário não-root `app` no `kie-engine-runtime/Dockerfile`.
- **Performance & Isolamento (`RN-015`):** `DMNRuntimeBuilder` executa **exclusivamente** no bootstrap HTTP ou listener Kafka (`compilationTimeMs` isolado do SLA); requisições `POST /api/v1/evaluate` realizam apenas leitura lock-free de `AtomicReference` e avaliação em memória (`evaluationTimeMs` sub-few-ms após aquecimento, Virtual Threads habilitadas).
- **Observabilidade (Logs/Métricas/Tracing):** Logs estruturados com `X-Correlation-Id`, `engineKey`, `instanceId`, `activeVersion`, `compilationTimeMs` e `evaluationTimeMs` — **nunca** imprimir `input`, `outputs` ou XML `.dmn` em logs (LGPD). Métricas Micrometer/Prometheus:
  - `plataforma_decisao_kie_active_rule_version` (Gauge, tags `engineKey`, `instanceId`)
  - `plataforma_decisao_kie_evaluations_total` (Counter, tags `engineKey`, `hasErrors`)
  - `plataforma_decisao_kie_evaluation_duration_seconds` (Timer, tag `engineKey`)
  - `plataforma_decisao_kie_compilation_duration_seconds` (Timer, tag `engineKey`)
  - `plataforma_decisao_kie_reloads_total` (Counter, tags `engineKey`, `outcome`)

### 2.7 Decomposição em Tarefas Técnicas
- [x] **T1 — Reactor Maven & Módulo `kie-engine-runtime`:** Registrar `<module>kie-engine-runtime</module>` em `apps/backend/pom.xml`, atualizar `apps/backend/engine-runtime/Dockerfile` (`COPY kie-engine-runtime/pom.xml ...`), criar `kie-engine-runtime/pom.xml` (sem MongoDB, com `decision-core` + `kie-dmn-core:10.2.0`), `KieEngineRuntimeApplication`, `application.yml` e `kie-engine-runtime/Dockerfile` não-root + healthcheck.
- [x] **T2 — Backend Domain & Application:** Implementar `KieRuntimeIdentity`, candidatos/metadados/comandos, exceções, portas (`KieSnapshotActivatedHookPort` pronto para `US-014`), `KieSnapshotLifecycleService` e `KieRuntimeEvaluationService` (`0` imports proibidos).
- [x] **T3 — Backend KIE Compiler, Evaluator, Memory & Bootstrap:** Implementar `KieDmnCompilerAdapter` (anti-XXE + `<= 512 KB` + `DMNRuntimeBuilder` medindo `compilationTimeMs`), `CompiledKieDmnEvaluatorAdapter` (paridade `BigDecimal`/temporais Jackson 3 com `US-011`), `InMemoryAtomicKieSnapshotStore` (CAS monotônico + LRU `1.000`), `ControlPlaneKieRestClientAdapter` e `KieRuntimeStartupBootstrap` (retry assíncrono offline).
- [x] **T4 — Backend Kafka Fan-out, REST & Observabilidade:** Implementar `KieRulePublishedKafkaListener`, `KieRulePublishedJsonMapper`, `KafkaKieRuntimeConfig` + DLT, `KieEvaluationController`, `KieRuntimeGlobalExceptionHandler`, `CorrelationIdFilter`, `PayloadSizeLimitFilter`, `KieRuntimeHealthIndicator` e gauges/timers Prometheus.
- [x] **T5 — Qualidade (Unitários, Mutação PITest >= 80%, Testcontainers):** Cobertura unitária em `evaluation.{domain,application}`, testes de compilação/avaliação DRD+FEEL+XXE+SHA256, `KieEngineRuntimeIT` com Testcontainers (`apache/kafka:4.2.2`, DLT para XXE/SHA256 inválido, autonomia `RN-008`, zero parsing em `/evaluate`, verificação `dependency:tree` Zero MongoDB) e PITest `>= 80%`.
- [x] **T6 — Documentação, Contratos & Sync do Cofre:** Criar [docs/contratos-rest-kie-engine-runtime.md](../../docs/contratos-rest-kie-engine-runtime.md), atualizar `apps/backend/README.md`, `CHANGELOG.md`, `EP-003`, mover história para `concluidas/` e atualizar `estado-sessao.md` (e promover `RN-015` para `ativa`).

---

## Camada 3 — Qualidade e Casos de Teste BDD (`garantir-qualidade`)

### 3.1 Cenários BDD (Gherkin)

```gherkin
Funcionalidade: Execução isolada de modelos DMN no microsserviço kie-engine-runtime (Apache KIE)

  Esquema do Cenário: CT-01 - Falha imediata no startup quando ENGINE_KEY é ausente ou inválido (RN-001)
    Dado que uma instância do kie-engine-runtime é iniciada com ENGINE_KEY "<engineKeyInvalida>"
    Quando o contexto de identidade do runtime é validado na inicialização
    Então o startup é interrompido imediatamente (fail-fast) por violar a regra "RN-001"

    Exemplos:
      | engineKeyInvalida                                                   |
      |                                                                     |
      | Credito_1                                                           |
      | ab                                                                  |
      | aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa   |

  Cenário: CT-02 - Inicialização saudável sem snapshot publicado e resposta 503 na avaliação
    Dado que uma instância do kie-engine-runtime inicia com ENGINE_KEY "credito-scorecard-dmn"
    E ainda não existe versão publicada para esse motor no Control Plane
    Quando o healthcheck e as informações do runtime são consultados
    Então a saúde da instância reporta status "UP" com detalhe "snapshotLoaded=false"
    E o endpoint de informações indica "engineType=APACHE_KIE_DMN" e ausência de versão ativa
    E uma solicitação de avaliação síncrona retorna "503 Service Unavailable" com código "ENGINE_NOT_READY"

  Cenário: CT-03 - Bootstrap HTTP com pré-compilação DMN e retentativa quando Control Plane está offline (RN-015)
    Dado que o Control Plane está inicialmente indisponível durante a subida do runtime
    Quando o runtime conclui a inicialização sem bloquear a porta HTTP
    Então uma nova tentativa em segundo plano é agendada automaticamente
    E assim que o Control Plane retorna o snapshot publicado versão 1
    Então o modelo DMN é validado contra XXE e checksum SHA-256, pré-compilado em memória e ativado na versão 1

  Cenário: CT-04 - Avaliação síncrona REST sobre modelo pré-compilado sem recompilação e conforme LGPD (RN-015)
    Dado que o runtime já pré-compilou o snapshot DMN versão 1 com decisões intermediária e final no DRD
    Quando um consumidor envia uma avaliação síncrona completa e outra filtrando decisionNames
    Então ambas retornam "200 OK" com "engineKey", "engineType=APACHE_KIE_DMN", "ruleVersion=1", "instanceId", resultados e "evaluationTimeMs"
    E nenhuma nova compilação DMN é executada durante as requisições de avaliação
    E nenhum valor de input ou output é registrado nos logs da aplicação

  Cenário: CT-05 - Autonomia offline após carga inicial (RN-008)
    Dado que a instância carregou e pré-compilou a versão 1 do motor "credito-scorecard-dmn"
    Quando o Control Plane fica completamente indisponível
    Então as chamadas síncronas de avaliação continuam retornando "200 OK" com base no snapshot em memória

  Cenário: CT-06 - Hot-reload via Kafka com pré-compilação, troca monotônica e fan-out multi-réplica (RN-006, RN-015)
    Dado que duas instâncias isoladas do motor "credito-scorecard-dmn" com instanceIds distintos estão ativas na versão 1
    Quando uma versão obsoleta 1 é publicada novamente
    Então a versão obsoleta é descartada sem alterar o estado ativo
    Quando uma nova versão válida 2 é publicada no tópico Kafka dedicado
    Então ambas as instâncias pré-compilam a versão 2 fora do caminho síncrono e ativam atomicamente a versão 2
    E avaliações subsequentes passam a refletir as regras da versão 2

  Cenário: CT-07 - Isolamento entre motores e idempotência por eventId (RN-007)
    Dado que a instância executa exclusivamente o motor "credito-scorecard-dmn" na versão 2
    Quando recebe um evento Kafka de publicação do motor "elegibilidade-seguro-dmn"
    Então o evento é descartado como "IGNORED_OTHER_ENGINE" sem alterar a versão ativa
    Quando recebe novamente um evento com "eventId" já processado
    Então o evento é descartado como "IGNORED_DUPLICATE_EVENT" sem nova compilação

  Esquema do Cenário: CT-08 - Resiliência DLT para mensagens inválidas, inseguras ou corrompidas (RN-014, RN-015)
    Dado que a instância executa o motor "credito-scorecard-dmn" com a versão 1 ativa e saudável
    Quando recebe no tópico Kafka um evento com "<tipoFalha>"
    Então a mensagem é encaminhada ao Dead Letter Topic dedicado sem retentativas infinitas
    E a versão 1 permanece intacta em memória atendendo avaliações com "200 OK"

    Exemplos:
      | tipoFalha                                      |
      | JSON corrompido                                |
      | checksum SHA-256 divergente                    |
      | XML DMN contendo DOCTYPE ou ENTITY (XXE)       |
      | XML DMN excedendo 512 KB                       |
      | XML DMN com erro estrutural ou expressão FEEL  |

  Esquema do Cenário: CT-09 - Validação de payload e erros ProblemDetail RFC 9457 na avaliação
    Dado que a instância está pronta para avaliação
    Quando um consumidor envia uma requisição com "<condicao>"
    Então a resposta retorna "400 Bad Request" em "application/problem+json" com código "VALIDATION_ERROR"
    E inclui o cabeçalho e a propriedade "correlationId"

    Exemplos:
      | condicao                              |
      | campo input ausente ou nulo           |
      | corpo JSON malformado                 |
      | corpo excedendo 65.536 bytes (64 KB)  |

  Cenário: CT-10 - Isolamento Zero MongoDB, métricas Prometheus e container não-root
    Dado que o módulo kie-engine-runtime é empacotado
    Quando suas dependências Maven e métricas são inspecionadas
    Então não existe nenhuma dependência de driver ou Spring Data MongoDB
    E o endpoint "/actuator/prometheus" expõe as métricas "plataforma_decisao_kie_*"
    E a imagem Docker executa com usuário não-root e healthcheck HTTP configurado
```

### 3.2 Matriz de Rastreabilidade

| Regra (`RN-XXX`) | Critério (`CA-XX`) | Cenário (`CT-XX`) | Camada de Teste / Verificação |
| :--- | :--- | :--- | :--- |
| `RN-001` | `CA-01` | `CT-01` | Unitário (`KieRuntimeIdentityTest`) |
| `RN-001`, `RN-015` | `CA-01` | `CT-02` | WebMvc (`KieEvaluationControllerTest`) + IT (`KieEngineRuntimeIT`) |
| `RN-015` | `CA-02` | `CT-03` | Unitário (`KieRuntimeStartupBootstrapTest`, `KieSnapshotLifecycleServiceTest`) + IT (`KieEngineRuntimeIT`) |
| `RN-015` | `CA-04`, `CA-05` | `CT-04` | Unitário (`KieRuntimeEvaluationServiceTest`, `CompiledKieDmnEvaluatorAdapterTest`) + IT (`KieEngineRuntimeIT`) |
| `RN-008` | `CA-05` | `CT-05` | IT (`KieEngineRuntimeIT` com stub HTTP desligado após bootstrap) |
| `RN-006`, `RN-015` | `CA-02` | `CT-06` | Unitário (`InMemoryAtomicKieSnapshotStoreTest`, `KieSnapshotLifecycleServiceTest`) + IT (`KieEngineRuntimeIT` fan-out 2 instâncias) |
| `RN-007` | `CA-02` | `CT-07` | Unitário (`KieSnapshotLifecycleServiceTest`) + IT (`KieEngineRuntimeIT`) |
| `RN-014`, `RN-015` | `CA-03` | `CT-08` | Unitário (`KieDmnCompilerAdapterTest`, `KieRulePublishedJsonMapperTest`) + IT (`KieEngineRuntimeIT` verificando DLT) |
| — | `CA-04` | `CT-09` | WebMvc (`KieEvaluationControllerTest` + `PayloadSizeLimitFilter`) + IT (`KieEngineRuntimeIT`) |
| `RN-008` | `CA-01`, `CA-05` | `CT-10` | Auditoria `dependency:tree`, IT (`/actuator/prometheus`) e `docker build` |

### 3.3 Alvos de Qualidade e Mutação
- **Testes Unitários & WebMvc:** `100%` passando (`0` falhas, `0` `@Disabled`).
- **Mutation Score (PITest `1.30.2`):** `>= 80%` (meta recomendada `>= 85%`) em `com.plataformadecisao.kieruntime.evaluation.domain.*` e `com.plataformadecisao.kieruntime.evaluation.application.*`, sem exclusão de classes de negócio.
- **Testes de Integração (Testcontainers `apache/kafka:4.2.2`):** `KieEngineRuntimeIT` `100%` verde cobrindo `CT-02`..`CT-10` com verificação real de DLT, fan-out e contador de compilações.
- **Isolamento & Pureza Hexagonal:** `0` dependências MongoDB em `kie-engine-runtime` (`dependency:tree`) e `0` imports proibidos em `evaluation/{domain,application}`.
- **Build de Containers:** `docker build` validado para `kie-engine-runtime/Dockerfile` e `engine-runtime/Dockerfile`.

---

## Camada 4 — Registro de Entrega e Sincronização (`escrever-documentacao`)

### 4.1 Checklist Definition of Done (DoD)
- [x] Novo módulo `kie-engine-runtime` implementado sem MongoDB e validado em Java 25 / Spring Boot 4.2
- [x] Testes unitários verdes, mutação PITest (`>= 80%`) e integração Testcontainers (`Kafka 4.2.2`) verdes
- [x] Referência REST/Kafka e `Dockerfile` documentados

### 4.2 Evidências e Documentos Atualizados
- **Comandos executados / Scores:**
  - Auditoria hexagonal (`evaluation/{domain,application}`): `HEXAGONAL_VIOLATIONS=0`.
  - Auditoria Zero MongoDB (`.\mvnw.cmd -pl kie-engine-runtime dependency:tree -B`): `TREE_LINES=72`, `MONGO_DEPS=0`.
  - Testes unitários & PITest (`.\mvnw.cmd -pl kie-engine-runtime test org.pitest:pitest-maven:mutationCoverage -B -o`): **`35/35`** passando; **Line Coverage `198/198 (100%)`**, **Mutation Score `74/81 (91%)`**, `0` mutantes sem cobertura, *test strength* `91%`.
  - Reactor completo com Testcontainers (`.\mvnw.cmd verify -B -o` com Docker Desktop `29.9.3`): **`347/347`** passando (`decision-core`: `52`; `control-plane`: `198` + `20` ITs; `engine-runtime`: `40` + `1` IT; `kie-engine-runtime`: `35` + `1` `KieEngineRuntimeIT` com `apache/kafka:4.2.2`), `0` falhas, `0` erros, `0` skips.
  - Validação Docker: `docker build -f kie-engine-runtime/Dockerfile -t pd-kie-engine-runtime:verify .` (`KIE_DOCKER_BUILD_EXIT=0`) e `docker build -f engine-runtime/Dockerfile -t pd-engine-runtime:verify .` (`ER_DOCKER_BUILD_EXIT=0`). Imagens temporárias removidas e Docker Desktop encerrado ao final.
  - Nota operacional: no Windows JDK 25 dentro do sandbox padrão, o *self-attach* do Mockito inline-mock-maker bloqueia; testes com Mockito/Testcontainers foram executados fora do sandbox mantendo as verificações estáticas no sandbox.
- **Arquivos atualizados no Projeto / Cofre:**
  - [docs/contratos-rest-kie-engine-runtime.md](../../docs/contratos-rest-kie-engine-runtime.md)
  - [apps/backend/pom.xml](../../apps/backend/pom.xml), [apps/backend/engine-runtime/Dockerfile](../../apps/backend/engine-runtime/Dockerfile) e novo módulo [apps/backend/kie-engine-runtime/](../../apps/backend/kie-engine-runtime/pom.xml)
  - [apps/backend/README.md](../../apps/backend/README.md), [README.md](../../README.md), [CHANGELOG.md](../../CHANGELOG.md)
  - [contexto/regras-negocio.md](../../contexto/regras-negocio.md) (`RN-015` -> `ativa`), [contexto/epicos/EP-003-motor-decisao-apache-kie-dmn.md](../../contexto/epicos/EP-003-motor-decisao-apache-kie-dmn.md) e [contexto/estado-sessao.md](../../contexto/estado-sessao.md)
