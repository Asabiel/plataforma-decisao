---
id: US-024
epico: EP-007
titulo: "Persistir trilha de auditoria (LGPD) e exibir Decision Trace visual no Portal"
status: concluida
prioridade: alta
regras_negocio: [RN-008, RN-013, RN-015, RN-023, RN-025]
adrs: [ADR-0001, ADR-0002, ADR-0003, ADR-0007]
atualizado_em: 2026-12-25
tags: [historia, auditoria, lgpd, decision-trace, explainability, kafka, ep-007]
---

# US-024 — Persistir trilha de auditoria (LGPD) e exibir Decision Trace visual no Portal

> **História Evolutiva em 4 Camadas:** história em `backlog/` com Camadas 1 e 2 refinadas; aguardando Camada 3 (BDD via `garantir-qualidade`) para cumprir o DoR. Consulte [quality-gates.md](../../../../vault/04-qualidade/quality-gates.md).

---

## Camada 1 — Visão de Negócio (`criar-historia-negocio`)

### 1.1 Contexto e Valor de Negócio
Quando um cliente ou auditor pergunta *"por que meu pedido foi negado ontem às 14h32?"*, hoje a plataforma não mantém uma trilha consultável das avaliações produtivas (`visao-produto.md` registrou esse item explicitamente como evolução pós-MVP). Em mercados regulados, explicabilidade por decisão (*evidence-by-design*) é requisito obrigatório de compliance.

Inspirado em **FICO Platform**, **IBM ADS** e **Trisotech**, esta história cria a **trilha de auditoria assíncrona** com **mascaramento LGPD pré-emissão**, retenção configurável e tela de **Decision Trace visual** — servindo também como fonte oficial para *backtesting* (`US-023`) e *Decision Analytics* (`US-026`).

### 1.2 Narrativa da História
- **Como** Aprovador de Risco e Governança (`PER-04`) e Engenheiro de Plataforma / SRE (`PER-02`)
- **Quero** consultar avaliações produtivas por `decisionId`, `correlationId`, motor, versão ou período e visualizar o caminho exato de regras/decisões executado com dados pessoais mascarados
- **Para que** eu atenda auditorias regulatórias e investigue contestações de negócio sem expor dados sensíveis nem degradar a latência dos motores.

### 1.3 Regras de Negócio Vinculadas
*(Registradas em [regras-negocio.md](../../contexto/regras-negocio.md))*
- `RN-008`, `RN-015`: Emissão de auditoria é estritamente assíncrona/não-bloqueante; indisponibilidade do Kafka nunca degrada `POST /api/v1/evaluate`.
- `RN-013`: Rastreio segregado e padronizado para `NATIVE` e `APACHE_KIE_DMN`.
- `RN-023` *(proposta)*: Registra `variant` (`CHAMPION` | `CHALLENGER` | `SHADOW`) quando houver experimento ativo.
- `RN-025` *(proposta)*: Toda avaliação produtiva pode emitir registro com `decisionId`, `correlationId`, versão, trace e payload **mascarado/hasheado antes de sair do runtime** para campos sensíveis (`pii = true` no contrato ou `auditPolicy.maskedFields` no motor DMN), com retenção TTL configurável.

### 1.4 Critérios de Aceite de Negócio
- `CA-01` **Identificador único e retorno ao consumidor:** Toda resposta `200 OK` de `POST /api/v1/evaluate` (`NATIVE` e `APACHE_KIE_DMN`) passa a incluir `decisionId` (UUIDv7/UUID) e aceita `X-Correlation-Id`.
- `CA-02` **Mascaramento LGPD antes da emissão:** Campos marcados como sensíveis (`pii: true` no contrato nativo ou listados em `auditPolicy.maskedFields` no motor DMN) recebem transformação configurável (`REDACT` → `"***"` ou `SHA256` hash com salt) **ainda em memória no runtime** antes de publicar o evento no Kafka — nunca trafegando nem persistindo PII em texto puro.
- `CA-03` **Emissão assíncrona não-bloqueante:** O runtime publica o evento de auditoria via fila limitada em memória; se o broker Kafka estiver lento/fora do ar, a resposta síncrona continua normalmente e apenas incrementa métrica de descarte (`audit_dropped_total`).
- `CA-04` **Consulta filtrada e retenção configurável:** No Portal, busca por `decisionId`, `correlationId`, `engineType`, `engineKey`, `ruleVersion`, `variant`, período e `matched`/`hasErrors` retorna resultados paginados; registros expiram automaticamente conforme `auditPolicy.retentionDays` (padrão `90` dias).
- `CA-05` **Visualização de *Decision Trace* passo a passo:**
  - Para `NATIVE`: exibe todas as linhas avaliadas (`MATCHED`, `NOT_MATCHED`, `DISABLED`, `SKIPPED`), destacando a regra aplicada e cada condição (`TRUE`/`FALSE`).
  - Para `APACHE_KIE_DMN`: exibe a lista/grafo ordenado das decisões do DRD com status (`SUCCEEDED`/`FAILED`), resultado mascarado e mensagens FEEL.

### 1.5 Escopo, Fora de Escopo e Dependências
- **Inclui:** `decisionId` nos runtimes, política `auditPolicy` (`enabled`, `sampleRate`, `retentionDays`, `piiFields`), mascaramento LGPD pré-emissão, tópico `decisions.audit.v1`, persistência MongoDB com TTL e UI `/audit` no Portal.
- **Não inclui (fora de escopo desta fatia):** armazenamento cold/WORM de 5+ anos em S3/Glacier (pode ser feito via Kafka Connect externo consumindo `decisions.audit.v1`); dashboards agregados de hit-rate e *drift* (cobertos na `US-026`).
- **Dependências:** `US-005`, `US-013`, `US-014` e integração aditiva com `US-022` (`variant`).

---

## Camada 2 — Refinamento Técnico / Engenharia de Software (`refinar-historia-tecnica`)

### 2.1 Análise de Impacto Arquitetural
- **Decisão Arquitetural / Nova ADR:** **criar `ADR-0007-trilha-auditoria-lgpd-e-analytics-assincrono.md`** (compartilhada com `US-026`) documentando mascaramento pré-emissão, fila *bounded* não-bloqueante nos runtimes, contrato canônico de `decisions.audit.v1` e estratégia de TTL/particionamento temporal.
- **`decision-core` (`com.plataformadecisao.core.audit`):**
  - `MaskingStrategy` (`NONE`, `REDACT`, `SHA256_HASH`), `PiiMasker` (navega campos aninhados por path simples com proteção contra profundidade excessiva), `DecisionAuditRecord` (modelo canônico sem payload sensível bruto).
  - Extensão opcional `boolean pii` em `InputFieldDefinition` e `OutputFieldDefinition` (default `false`, retrocompatível).
- **`engine-runtime` & `kie-engine-runtime` (zero MongoDB):**
  - `AuditEventDispatcher`: fila `ArrayBlockingQueue(4096)` com *batching* assíncrono para Kafka (`linger.ms=20`, `compression.type=lz4`/`zstd`). Controlado por `APP_AUDIT_ENABLED` (default `true`), `APP_AUDIT_SAMPLE_RATE` (`1.0` default) e `APP_AUDIT_MASKING_SALT`.
  - `POST /api/v1/evaluate`: adiciona campo aditivo `decisionId` na resposta; no motor nativo, captura `ruleTraces` compactos (flag `APP_AUDIT_INCLUDE_TRACE=true`); no KIE DMN, captura `decisions[]` e `messages[]`.
  - **Propagação de configuração de máscara:** snapshot publicado (`rules.published.v1` / `kie.rules.published.v1`) inclui opcionalmente `auditPolicy` (`maskedFields`, `maskingMode`) — garantindo autonomia offline total (`RN-008`) sem consultar o `control-plane`!
- **`control-plane` (novo pacote `com.plataformadecisao.controlplane.audit`):**
  - Consumidor Kafka em `group.id = plataforma-decisao.control-plane.audit` gravando em lote (`insertMany` idempotente por `_id = decisionId`, ignorando `DuplicateKeyException`) em `decision_audit_logs`.
  - Porta de consulta `SearchDecisionAuditUseCase` (reutilizada pela `US-023` quando `sourceType = AUDIT_SAMPLE` — filtrando registros com `inputMasked` íntegro).
- **Frontend Angular:** nova feature lazy `features/audit/` em `/audit` e `/audit/:decisionId`.

### 2.2 Contratos REST (OpenAPI)

| Método e Rota | Request DTO / Query | Response (`2xx`) | Erros (`ProblemDetail`) | Idempotência |
| :--- | :--- | :--- | :--- | :--- |
| `POST /api/v1/evaluate` *(runtimes)* | Inalterado | Campo aditivo `decisionId` (`UUID`) | Inalterados | — |
| `GET /api/v1/audit/decisions` | Query: `engineType?`, `engineKey?`, `ruleVersion?`, `variant?`, `correlationId?`, `matched?`, `hasErrors?`, `from`, `to`, `page`, `size` | `200 OK` (`PagedResponse<DecisionAuditSummaryResponse>`) | `400` (janela `> 31` dias), `422` | Sim (`GET`) |
| `GET /api/v1/audit/decisions/{decisionId}` | — | `200 OK` (`DecisionAuditDetailResponse` com `trace[]`) | `404 AUDIT_RECORD_NOT_FOUND` | Sim (`GET`) |
| `PUT /api/v1/{base}/{engineKey}` *(base: `engines` \| `kie-engines`)* | Campo aditivo `auditPolicy: { enabled, sampleRate, retentionDays, maskedFields[] }` | `200 OK` | `422 INVALID_AUDIT_POLICY` | Sim (otimista) |

### 2.3 Mensageria Kafka (KRaft)
- **Novo tópico:** `plataforma-decisao.decisions.audit.v1` (DLT: `plataforma-decisao.decisions.audit.v1-dlt`).
- **Partition Key:** `<engineType>:<engineKey>`.
- **Retenção sugerida do tópico:** `7` dias (ou conforme política do cluster) — permite reprocessamento por `US-026` (Analytics) ou consumo por SIEM/Data Lake externo.
- **Múltiplos Consumer Groups independentes:**
  - `plataforma-decisao.control-plane.audit` (`US-024`)
  - `plataforma-decisao.control-plane.analytics` (`US-026`)
- **Payload Envelope (`1.0`):** `{ eventId, eventType: "plataforma-decisao.decisions.evaluated.audit", eventVersion: "1.0", occurredAt, source, correlationId, aggregateId: decisionId, payload: { decisionId, engineType, engineKey, ruleVersion, variant, instanceId, matched, appliedRuleId, hasErrors, evaluationTimeMs, inputMasked, outputMasked, trace, evaluatedAt } }`.
- **Idempotência:** `_id = decisionId` no MongoDB (duplicatas de rebalance Kafka são descartadas sem erro).

### 2.4 Modelagem MongoDB (`plataforma_decisao_db`)
- **Nova coleção `decision_audit_logs`:**
  - Campos: `_id` (`decisionId`), `correlationId`, `engineType`, `engineKey`, `ruleVersion`, `variant`, `instanceId`, `matched`, `appliedRuleId`, `hasErrors`, `evaluationTimeMs`, `inputMasked` (`Document`), `outputMasked` (`Document`), `trace` (`List<Document>`), `evaluatedAt` (`Instant`), `expiresAt` (`Instant`).
  - Índices obrigatórios:
    - `{ correlationId: 1 }`
    - `{ engineType: 1, engineKey: 1, evaluatedAt: -1 }`
    - `{ engineType: 1, engineKey: 1, ruleVersion: 1, evaluatedAt: -1 }`
    - `{ expiresAt: 1 }` (**TTL `expireAfterSeconds: 0`** — permite retenção por motor via cálculo de `expiresAt = evaluatedAt + retentionDays`!).
- **Coleções `engines` / `kie_engines`:** subdocumento opcional `auditPolicy`.

### 2.5 Impacto Frontend Angular 22+
- **Rotas lazy:** `/audit` e `/audit/:decisionId` (item **"Auditoria"** no menu lateral `LayoutShellComponent`, visível para `VIEWER`, `APPROVER`, `OPERATOR`, `ADMIN`).
- **Componentes (`OnPush`, `Signals`):** `AuditSearchBarComponent`, `AuditTableComponent`, `DecisionTraceNativeViewerComponent` (tabela expansível de condições `TRUE`/`FALSE`) e `DecisionTraceDmnViewerComponent` (cadeia ordenada de nós DRD com status/mensagens FEEL).
- **Estados de UX:** `loading`, `empty`, `error` (`ProblemDetail`), aviso visual indicando `"Campos sensíveis mascarados (LGPD)"` e botão copiar `decisionId`/`correlationId`.

### 2.6 Requisitos Não Funcionais (Segurança, Performance, Observabilidade)
- **Segurança & LGPD:** mascaramento obrigatório **antes** da serialização Kafka (nunca enviar PII bruta à rede); `APP_AUDIT_MASKING_SALT` via env var/Secret (nunca versionado); acesso à rota `/api/v1/audit/**` protegido por RBAC (`US-021`).
- **Performance:** emissão assíncrona *bounded* com `< 0.15 ms` de overhead no caminho quente; paginação obrigatória com limite de janela de busca (`<= 31` dias).
- **Observabilidade:** `plataforma_decisao_audit_emitted_total`, `plataforma_decisao_audit_dropped_total` (alerta SRE se `> 0`) e `plataforma_decisao_audit_ingest_lag`.

### 2.7 Decomposição em Tarefas Técnicas
- [x] **Backend Core:** Criar `PiiMasker`, `MaskingStrategy`, `DecisionAuditRecord` e flag `pii` nos campos de contrato em `decision-core`.
- [x] **Backend Runtimes (`engine-runtime` + `kie-engine-runtime`):** Gerar `decisionId`, propagar `auditPolicy` no snapshot, implementar `AuditEventDispatcher` *bounded* e produtor Kafka `decisions.audit.v1`.
- [x] **Backend Control Plane:** Criar pacote `audit` com consumidor em lote, coleção `decision_audit_logs` (TTL via `expiresAt`), endpoints `/api/v1/audit/decisions*` e porta de amostragem para `US-023`.
- [x] **Frontend Angular:** Criar feature `features/audit/`, viewers de trace (`NATIVE` e `APACHE_KIE_DMN`) e configuração `auditPolicy` nos formulários de motor.
- [x] **Testes Unitários / Mutação / Integração / E2E:** Unitários de mascaramento (`REDACT`, `SHA256_HASH`, campos aninhados), fila cheia sem bloquear avaliação; Testcontainers (`mongo:8` + `apache/kafka:4.2.2`) validando idempotência e TTL; PITest `>= 80%`; Vitest/StrykerJS `>= 75%`; Playwright E2E cobrindo busca por `decisionId` e renderização do trace.
- [x] **Documentação / ADR / Sync:** Criar `ADR-0007`, atualizar contratos REST, promover `RN-025` e atualizar `CHANGELOG.md`.

---

## Camada 3 — Qualidade e Casos de Teste BDD (`garantir-qualidade`)

```gherkin
Funcionalidade: Trilha de auditoria persistida (LGPD) e Decision Trace visual

  Cenário: CT-01 - Toda avaliação síncrona retorna decisionId único (NATIVE e APACHE_KIE_DMN)
    Dado que um runtime está pronto com uma versão publicada carregada
    Quando um consumidor envia "POST /api/v1/evaluate" com "X-Correlation-Id"
    Então a resposta "200 OK" deve conter um "decisionId" UUID único e o campo "variant"

  Esquema do Cenário: CT-02 - Mascaramento LGPD aplicado em memória antes da emissão (RN-025)
    Dado que o campo "<campo>" está marcado como sensível na política do motor
    Quando o registro de auditoria é preparado com estratégia "<estrategia>"
    Então o valor em texto puro jamais deve estar presente no evento publicado no Kafka
    E o valor salvo deve corresponder a "<resultado>"

    Exemplos:
      | campo        | estrategia  | resultado        |
      | cpf          | REDACT      | ***              |
      | cliente.cpf  | SHA256_HASH | prefixo sha256:  |

  Cenário: CT-03 - Fila cheia ou Kafka indisponível não degrada avaliação síncrona (RN-008)
    Dado que a fila assíncrona de auditoria está cheia ou o broker Kafka está indisponível
    Quando uma avaliação síncrona é executada
    Então o runtime deve responder "200 OK" normalmente
    E deve incrementar a métrica "plataforma_decisao_audit_dropped_total"

  Cenário: CT-04 - Ingestão idempotente e expiração TTL configurável (RN-025)
    Dado que o evento de auditoria com decisionId "dec-100" é entregue duas vezes pelo Kafka
    Quando o control-plane consome ambos os eventos
    Então apenas um documento deve existir em "decision_audit_logs" com "_id = dec-100"
    E o campo "expiresAt" deve refletir evaluatedAt somado a auditPolicy.retentionDays

  Cenário: CT-05 - Busca filtrada rejeita janela superior a 31 dias
    Dado que o usuário consulta "GET /api/v1/audit/decisions"
    Quando informa um intervalo de datas superior a 31 dias
    Então a API deve rejeitar a consulta com HTTP "400"

  Cenário: CT-06 - Visualização de Decision Trace passo a passo no Portal
    Dado que existem registros de auditoria para motores NATIVE e APACHE_KIE_DMN
    Quando o auditor acessa "/audit/:decisionId"
    Então o Portal deve exibir aviso "Campos sensíveis mascarados (LGPD)"
    E renderizar as condições avaliadas (TRUE/FALSE) para NATIVE ou nós DRD e mensagens FEEL para APACHE_KIE_DMN
```

### Matriz de Rastreabilidade (`RN <-> CA <-> CT <-> Camada de Teste`)

| Regra | Critério | Cenário | Camada de Teste |
| :--- | :--- | :--- | :--- |
| `RN-025` | `CA-01` | `CT-01` | Unitário (`engine-runtime` / `kie-engine-runtime`) |
| `RN-025` | `CA-02` | `CT-02` | Unitário (`decision-core` `PiiMasker`) + Runtimes |
| `RN-008`, `RN-025` | `CA-03` | `CT-03` | Unitário (`AuditEventDispatcher`) |
| `RN-025` | `CA-04` | `CT-04` | Testcontainers (`Onda2ExperimentationExplainabilityIT`) |
| `RN-025` | `CA-04` | `CT-05` | Unitário + `@WebMvcTest` |
| `RN-013`, `RN-025` | `CA-05` | `CT-06` | Vitest + Playwright E2E |

---

## Camada 4 — Registro de Entrega e Sincronização (`escrever-documentacao`)

- **Data de conclusão:** `2026-12-25`
- **Status:** `concluida` (`RN-025` promovida para `ativa` em `regras-negocio.md`; `ADR-0007` aceita)
- **Evidências reais verificadas:**
  - **Pureza hexagonal:** `HEXAGONAL_PURITY_OK (0 violations)`.
  - **Reactor Maven (`.\mvnw.cmd verify` com Testcontainers `mongo:8` + `apache/kafka:4.2.2`):** **`456/456`** (`0` falhas, `0` erros, `0` skips) — `decision-core`: `84`; `control-plane`: `249` unitários/`@WebMvcTest` (incl. `AuditServicesTest`) + `22` ITs (incl. `Onda2ExperimentationExplainabilityIT`); `engine-runtime`: `50` + `1` IT; `kie-engine-runtime`: `49` + `1` IT.
  - **PITest (`>= 80%`, sem exclusões):** `decision-core` **`81%`** (`666/825`, linha `95%`), `control-plane` **`80%`** (`1124/1405`, linha `97%`, força `83%`), `engine-runtime` **`86%`** (`111/129`, linha `100%`, `0` noCov), `kie-engine-runtime` **`85%`** (`135/159`, linha `100%`, `0` noCov).
  - **Frontend Angular 22+:** Vitest `70/70` arquivos / `180/180` testes; `ng build` Initial `301.15 kB` (`82.58 kB` gzip); StrykerJS Onda 2 **`83.80%`** (`audit.store.ts` `76.19%`, `0` sem cobertura); Playwright E2E `17/17` (incluindo `e2e/onda2-experimentation-explainability.spec.ts`).
  - **Smoke live & cleanup:** `control-plane` `/actuator/health` `UP`, `GET /api/v1/audit/decisions` `HTTP 200`, `docker compose down` (sem `-v`) e `ALL_PORTS_FREE`.
- **Nota:** checkbox visual para `pii` no `contract-fields-editor` ficou opcional para evolução futura (API/modelo `engine.model.ts` e mascaramento via `auditPolicy.maskedFields` nos formulários já estão ativos e verificados).
- **Docs sincronizados:** `ADR-0007`, `regras-negocio.md`, `contratos-rest-control-plane.md`, `contratos-rest-engine-runtime.md`, `contratos-rest-kie-engine-runtime.md`, `README.md`, `CHANGELOG.md`, `EP-007` e `estado-sessao.md`.
