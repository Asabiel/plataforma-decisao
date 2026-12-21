---
id: US-012
epico: EP-003
titulo: "Publicar snapshots imutáveis DMN com Embedded Outbox e distribuir via Kafka"
status: concluida
prioridade: alta
regras_negocio: [RN-006, RN-007, RN-013, RN-014, RN-015]
adrs: [ADR-0001, ADR-0002, ADR-0003]
atualizado_em: 2026-11-23
tags: [historia, apache-kie, dmn, publicacao, outbox, kafka, imutabilidade, ep-003]
---

# US-012 — Publicar snapshots imutáveis DMN com Embedded Outbox e distribuir via Kafka

> **História Evolutiva em 4 Camadas:** Consulte [quality-gates.md](../../../../vault/04-qualidade/quality-gates.md) para validar DoR e DoD.

---

## Camada 1 — Visão de Negócio (`criar-historia-negocio`)

### 1.1 Contexto e Valor de Negócio
Quando um modelo `.dmn` em rascunho é validado no Sandbox DMN (`US-011`), ele precisa ser congelado em uma versão **estritamente imutável e sequencial** (`v1`, `v2`, ...) e distribuído de forma confiável para todas as réplicas do novo microsserviço `kie-engine-runtime`.

Seguindo a decisão arquitetural da plataforma (`ADR-0002`), a publicação DMN deve garantir atomicidade sem transações multi-documento (usando *Embedded Outbox* no snapshot), idempotência via `Idempotency-Key`, integridade via hash criptográfico SHA-256 e respeito rigoroso ao teto de `512 KB` no XML `.dmn` para manter o evento Kafka sempre seguro abaixo de `1 MB`.

### 1.2 Narrativa da História
- **Como** Analista de Regras de Negócio (`PER-01`)
- **Quero** publicar versões imutáveis do rascunho `.dmn`, consultar o histórico de snapshots publicados e visualizar qualquer versão antiga em modo somente leitura no Portal
- **Para que** cada alteração em produção seja auditável, reproduzível no Sandbox e distribuída de forma garantida e ordenada para os containers Apache KIE em execução.

### 1.3 Regras de Negócio Vinculadas
*(Todas registradas em [regras-negocio.md](../../contexto/regras-negocio.md))*
- `RN-006`: Imutabilidade estrita de snapshots publicados e numeração sequencial por motor (`v1`, `v2`...).
- `RN-007`: Chave de partição por `engineKey` para ordenação e isolamento no consumo pelo runtime correspondente.
- `RN-013`, `RN-014`: Publicação exige domínio segregado `APACHE_KIE_DMN` e `.dmn` validado, protegido contra XXE e `<= 512 KB` antes de gravar e emitir evento.
- `RN-015` *(proposta)*: Snapshot contém todo o XML autocontido + SHA-256 para compilação independente pelo runtime.

### 1.4 Critérios de Aceite de Negócio
- `CA-01` **Publicação atômica e validações pré-publicação:** A publicação congela o XML `.dmn` do rascunho ativo com numeração sequencial (`1`, `2`, `3`...), *checksum* SHA-256, autor e notas de versão; tentativa sem rascunho válido, acima de `512 KB` ou com erro de compilação DMN é bloqueada (`404`/`422`) sem incrementar versão.
- `CA-02` **Idempotência e concorrência otimista:** Reenvios com a mesma `Idempotency-Key` e mesmo payload retornam a versão já publicada sem duplicar snapshot; reutilizar `Idempotency-Key` com payload divergente retorna conflito (`409`); divergência na versão esperada do rascunho também retorna `409`.
- `CA-03` **Imutabilidade garantida:** Operações de alteração ou exclusão sobre uma versão publicada são recusadas (`405 Method Not Allowed`), e consultas retornam o snapshot `.dmn` autocontido (`latest` e por número da versão).
- `CA-04` **Distribuição confiável em tópico dedicado:** O snapshot registra estado de despacho (`PENDING` -> `SENT`/`FAILED`) via *Embedded Outbox* com retentativa agendada e publica no tópico Kafka dedicado aos motores DMN usando `engineKey` como chave de partição, mantendo payloads abaixo do limite padrão de `1 MB` do broker (`RN-014`).
- `CA-05` **Histórico, visualizador *read-only* e re-simulação no Portal:** A área DMN do Portal lista o histórico de versões com versão ativa destacada e status de despacho, permite abrir o diagrama publicado em modo **somente leitura** e oferece atalho direto para simular aquela versão publicada no Sandbox DMN (`US-011`).

### 1.5 Escopo, Fora de Escopo e Dependências
- **Inclui:**
  - Fluxo completo de publicação DMN no backend (MongoDB append-only, Embedded Outbox, produtor Kafka em tópico DMN dedicado, endpoints `/publish` e `/versions*` e métricas).
  - Tela de histórico de versões DMN, modal de publicação, visualizador *read-only* do diagrama e integração com Sandbox `target=PUBLISHED`.
- **Não inclui (fora de escopo desta fatia):**
  - Consumo em memória pelo microsserviço `kie-engine-runtime` (`US-013`).
  - Aprovação em duas etapas (*maker-checker*) ou *rollback* automático.
- **Diretriz de Mitigação:** utilizar tópico Kafka distinto do fluxo nativo (`plataforma-decisao.kie.rules.published.v1`), garantir que o XML publicado já passe pela sanitização anti-XXE e respeite `<= 512 KB`, e usar `Embedded Outbox` compatível com MongoDB standalone.
- **Dependências:** `US-011` (`Sandbox DMN`).

---

## Camada 2 — Refinamento Técnico / Engenharia de Software (`refinar-historia-tecnica`)

### 2.1 Análise de Impacto Arquitetural
- **Contexto / Módulos afetados:**
  - **Backend `decision-core` (`com.plataformadecisao.core.publication`):** nova classe utilitária pura `DmnSnapshotChecksum` (`computeSha256(String dmnXml)`) aplicando SHA-256 diretamente sobre os bytes `UTF-8` exatos de `dmnXml` (formato hexadecimal minúsculo de `64` caracteres), garantindo paridade exata entre publicação (`control-plane`) e verificação no `kie-engine-runtime` (`US-013`, `ADR-0001`).
  - **Backend `control-plane` — bounded context `kiedmn/`:**
    - `domain/model/`: `KieDmnSnapshot`, `KiePublicationDispatch`, `KiePublicationDispatchStatus` (`PENDING`, `SENT`, `FAILED`), `PublishKieDmnCommand`, `PublishKieDmnResult`, `PublishedKieVersionsPage`, `KieIdempotencyRecord`.
    - `domain/exception/`: reutilizar ou especializar conflito de idempotência (`KieIdempotencyConflictException` -> `409 IDEMPOTENCY_CONFLICT`) preservando `KieDmnPublishedSnapshotNotFoundException` (`404 KIE_SNAPSHOT_NOT_FOUND`), `KieDmnDraftNotFoundException` (`404 KIE_DRAFT_NOT_FOUND`) e `KieDmnDraftConcurrencyException` (`409 KIE_DRAFT_CONCURRENCY_CONFLICT`).
    - `domain/port/in/`: `PublishKieDmnVersionUseCase`, `ListPublishedKieVersionsUseCase`, `GetPublishedKieVersionUseCase`, `GetLatestPublishedKieVersionUseCase`.
    - `domain/port/out/`: `KieDmnSnapshotRepositoryPort`, `KieEngineVersionSequencePort`, `KieIdempotencyStorePort`, `KieDmnPublishedEventPublisherPort` (mantendo 100% pureza Java 25 em `domain/` e `application/`).
    - `application/service/`: `KieDmnPublicationService` (orquestra idempotência, validação prévia DMN via `DmnModelValidatorPort`, alocação atômica sequencial e gravação com Outbox) e `KieDmnPublicationOutboxRelay` (despacho imediato e varredura agendada de pendentes).
    - `adapter/out/persistence/`: `KieDmnSnapshotDocument`, `SpringDataKieDmnSnapshotRepository`, `MongoKieDmnSnapshotRepositoryAdapter`, **`MongoKiePublishedSnapshotReaderAdapter`** (substituindo o `NoOpKiePublishedSnapshotReaderAdapter` da `US-011` no `Sandbox DMN` `target=PUBLISHED`!), `MongoKieEngineVersionSequenceAdapter`, `KieIdempotencyKeyDocument`, `SpringDataKieIdempotencyKeyRepository`, `MongoKieIdempotencyStoreAdapter`.
    - `adapter/out/messaging/`: `KieDmnPublishedEventEnvelope` + `KafkaKieDmnPublishedEventPublisherAdapter` + `KieDmnPublicationOutboxScheduler`.
    - `adapter/in/web/`: `KieDmnPublicationController`, `KieDmnPublicationWebMapper`, DTOs (`PublishKieDmnRequest`, `KieDmnSnapshotResponse`, `KieDmnVersionSummaryResponse`, `KieDmnPublicationDispatchResponse`).
    - `config/`: registro de beans em `KieEngineBeanConfig` e remoção/desativação do `NoOpKiePublishedSnapshotReaderAdapter` quando o adaptador MongoDB real estiver ativo.
  - **Frontend Angular (`apps/frontend/src/app/features/kie-engines/`):**
    - Nova rota *lazy-loaded* `/kie-engines/:engineKey/versions` e componentes `pages/` + `ui/` + `data/` + `models/`, além de habilitar propriedade `[readOnly]="true"` em `DmnVisualEditorHostComponent` (já suportada internamente por `DmnEditorLoaderService.openEditor`).
- **Decisões Arquiteturais / ADRs:** Nenhuma nova ADR necessária; segue integralmente [ADR-0001](../../contexto/adrs/ADR-0001-arquitetura-multimodulo-control-execution-plane.md) (`decision-core` compartilhado), [ADR-0002](../../contexto/adrs/ADR-0002-modelo-regras-outbox-fanout-runtime.md) (*Embedded Outbox* em MongoDB standalone + `$inc`/`$max` atômico + `acks=all`) e [ADR-0003](../../contexto/adrs/ADR-0003-motor-apache-kie-dmn.md) (segregação `RN-013`, anti-XXE e teto `512 KB` `RN-014`).

### 2.2 Contratos REST (OpenAPI)
*(Prefixo base `/api/v1/kie-engines/{engineKey}` com header `X-Correlation-Id` propagado pelo `CorrelationIdFilter`)*

| Método e Rota | Request DTO / Headers | Response (`2xx`) | Erros (`ProblemDetail` — RFC 9457) | Idempotência |
| :--- | :--- | :--- | :--- | :--- |
| `POST /api/v1/kie-engines/{engineKey}/publish` | `PublishKieDmnRequest` + headers `Idempotency-Key` (opcional, max 128), `X-Actor-Id` (opcional, default `"portal-analyst"`) | `201 Created` (`Location: /api/v1/kie-engines/{engineKey}/versions/{versionNumber}`) ou `200 OK` (replay idempotente) + `KieDmnSnapshotResponse` | `400` (`VALIDATION_ERROR`, `DMN_PAYLOAD_TOO_LARGE`, `DMN_SECURITY_VIOLATION`), `404` (`KIE_ENGINE_NOT_FOUND`, `KIE_DRAFT_NOT_FOUND`), `409` (`KIE_DRAFT_CONCURRENCY_CONFLICT`, `IDEMPOTENCY_CONFLICT`), `422` (`INVALID_DMN_MODEL`) | **Sim** (via `Idempotency-Key` + `requestHash`) |
| `GET /api/v1/kie-engines/{engineKey}/versions` | Query `?page=0&size=20` (`page >= 0`, `1 <= size <= 100`) | `200 OK` + `PagedResponse<KieDmnVersionSummaryResponse>` (ordenado `versionNumber DESC`) | `400` (`VALIDATION_ERROR`), `404` (`KIE_ENGINE_NOT_FOUND`) | Sim (`GET`) |
| `GET /api/v1/kie-engines/{engineKey}/versions/latest` | Path `{engineKey}` | `200 OK` + `KieDmnSnapshotResponse` (*read-only*, consumido pelo Portal e bootstrap do `kie-engine-runtime`) | `404` (`KIE_ENGINE_NOT_FOUND`, `KIE_SNAPSHOT_NOT_FOUND`) | Sim (`GET`) |
| `GET /api/v1/kie-engines/{engineKey}/versions/{versionNumber}` | Path `{engineKey}`, `{versionNumber}` (`>= 1`) | `200 OK` + `KieDmnSnapshotResponse` (*read-only*) | `400` (`VALIDATION_ERROR`), `404` (`KIE_ENGINE_NOT_FOUND`, `KIE_SNAPSHOT_NOT_FOUND`), `405` (`METHOD_NOT_ALLOWED` para `PUT`/`PATCH`/`DELETE`) | Sim (`GET`) |

**Exemplos de Payloads JSON (`POST /publish` e `KieDmnSnapshotResponse`):**

```json
// Request: POST /api/v1/kie-engines/credito-scorecard-dmn/publish
// Headers: Idempotency-Key: 9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d | X-Actor-Id: analista.maria
{
  "expectedDraftVersion": 1,
  "releaseNotes": "Ajuste nas faixas do Scorecard COLLECT SUM e limite FEEL de aprovação."
}
```

```json
// Response: 201 Created
// Location: /api/v1/kie-engines/credito-scorecard-dmn/versions/1
{
  "snapshotId": "019a1c80-3f2b-7000-9c44-5b1122334455",
  "engineKey": "credito-scorecard-dmn",
  "versionNumber": 1,
  "dmnXml": "<?xml version=\"1.0\" encoding=\"UTF-8\"?>...",
  "modelSummary": {
    "modelNamespace": "https://plataforma-decisao.local/dmn/credito-scorecard-dmn",
    "modelName": "CreditoScorecardDRD",
    "decisionNames": ["PontuacaoPerfil", "BonusRelacionamento", "DecisaoCreditoFinal"],
    "inputDataNames": ["idade", "rendaMensal", "relacionamentoMeses", "produtosAtivos"]
  },
  "xmlSizeBytes": 6420,
  "checksumSha256": "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
  "releaseNotes": "Ajuste nas faixas do Scorecard COLLECT SUM e limite FEEL de aprovação.",
  "publishedBy": "analista.maria",
  "publishedAt": "2026-11-22T22:15:00Z",
  "publicationDispatch": {
    "eventId": "019a1c80-3f2d-7000-9d55-6c2233445566",
    "status": "SENT",
    "attempts": 1,
    "lastAttemptAt": "2026-11-22T22:15:00Z",
    "publishedToKafkaAt": "2026-11-22T22:15:00Z",
    "lastError": null
  }
}
```

> **Imutabilidade (`RN-006`):** `KieDmnPublicationController` não expõe métodos `PUT`, `PATCH` nem `DELETE` para `/versions/{versionNumber}`; o `GlobalExceptionHandler` já responde `405 Method Not Allowed` (`METHOD_NOT_ALLOWED`) via `HttpRequestMethodNotSupportedException`.

### 2.3 Mensageria Kafka (KRaft)
- **Tópico produzido:** `${APP_KAFKA_TOPICS_KIE_RULES_PUBLISHED:plataforma-decisao.kie.rules.published.v1}` (distinto de `plataforma-decisao.rules.published.v1` do domínio nativo `RN-013`).
- **Tópicos consumidos:** `N/A` (apenas produtor no `control-plane`; consumido pelo `kie-engine-runtime` a partir da `US-013`).
- **Partition Key:** `engineKey` (`RN-007` — garante ordenação estrita de versões `v1`, `v2`, `v3` do mesmo motor DMN na mesma partição).
- **Garantias de Produtor & Headers UTF-8:** `acks=all`, `enable.idempotence=true`, `retries=5`, serialização Jackson 3 (`JsonMapper`); headers UTF-8: `eventId`, `eventType=plataforma-decisao.kie.rules.published`, `correlationId`, `engineKey`, `engineType=APACHE_KIE_DMN`, `contentType=application/json`.
- **Payload dentro do Envelope Padrão (`eventVersion: "1.0"`):**
  ```json
  {
    "eventId": "019a1c80-3f2d-7000-9d55-6c2233445566",
    "eventType": "plataforma-decisao.kie.rules.published",
    "eventVersion": "1.0",
    "occurredAt": "2026-11-22T22:15:00Z",
    "source": "control-plane",
    "correlationId": "8f2c1a90-4a12-4c11-9d21-10f03e220001",
    "aggregateId": "credito-scorecard-dmn",
    "payload": {
      "snapshotId": "019a1c80-3f2b-7000-9c44-5b1122334455",
      "engineKey": "credito-scorecard-dmn",
      "engineType": "APACHE_KIE_DMN",
      "versionNumber": 1,
      "checksumSha256": "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
      "xmlSizeBytes": 6420,
      "modelSummary": {
        "modelNamespace": "https://plataforma-decisao.local/dmn/credito-scorecard-dmn",
        "modelName": "CreditoScorecardDRD",
        "decisionNames": ["PontuacaoPerfil", "BonusRelacionamento", "DecisaoCreditoFinal"],
        "inputDataNames": ["idade", "rendaMensal", "relacionamentoMeses", "produtosAtivos"]
      },
      "dmnXml": "<?xml version=\"1.0\" encoding=\"UTF-8\"?>...",
      "releaseNotes": "Ajuste nas faixas do Scorecard COLLECT SUM e limite FEEL de aprovação.",
      "publishedBy": "analista.maria",
      "publishedAt": "2026-11-22T22:15:00Z"
    }
  }
  ```
- **Estratégia de Retry / Outbox:** **Embedded Outbox** no documento imutável de `kie_snapshots` (`publicationDispatch`: `PENDING -> SENT | FAILED`) compatível com MongoDB 8 standalone (`ADR-0002`). Após gravar o snapshot, `KieDmnPublicationOutboxRelay` tenta o envio síncrono/rápido imediatamente com o `eventId` fixo; em falha do broker, persiste `FAILED`/`PENDING` com `attempts++` e `KieDmnPublicationOutboxScheduler` (`@Scheduled` usando `app.outbox.relay.fixed-delay-ms` e `max-attempts=5`) reprocessa pendentes sem alterar o `eventId`. Como `xmlSizeBytes <= 524.288` (`512 KB`, `RN-014`), o envelope JSON completo mantém margem folgada abaixo do limite padrão de `1 MB` do Kafka.

### 2.4 Modelagem MongoDB (`plataforma_decisao_db`)
- **Coleções impactadas:**
  1. `kie_engines` *(evolução retrocompatível)*:
     - Novo campo `publishedVersionSequence: Integer` atualizado atomicamente via `findAndModify` (`$inc: { publishedVersionSequence: 1 }`) juntamente com `$max: { latestPublishedVersion: versionNumber }` e `$set: { updatedAt: publishedAt }`.
  2. `kie_snapshots` *(nova coleção append-only)*:
     - `_id`: `String` (UUID)
     - `engineKey`: `String`
     - `versionNumber`: `Integer` (`>= 1`)
     - `dmnXml`: `String` (`<= 512 KB` UTF-8)
     - `modelSummary`: subdocumento embutido (`modelNamespace`, `modelName`, `decisionNames`, `inputDataNames`)
     - `xmlSizeBytes`: `int`
     - `checksumSha256`: `String` (`64` hex lowercase)
     - `releaseNotes`: `String` (nullable, `<= 500`)
     - `publishedBy`: `String`
     - `publishedAt`: `Instant` (UTC)
     - `publicationDispatch`: subdocumento embutido (`eventId`, `status`, `attempts`, `lastAttemptAt`, `publishedToKafkaAt`, `lastError`)
  3. `kie_idempotency_keys` *(nova coleção dedicada para isolamento `RN-013`, evitando colisão de chave caso exista motor nativo homônimo em `idempotency_keys`)*:
     - `_id`: `String` composto `<engineKey>:<idempotencyKey>`
     - `requestHash`: `String` (SHA-256 canônico de `engineKey + expectedDraftVersion + releaseNotes`)
     - `snapshotId`: `String`
     - `versionNumber`: `Integer`
     - `createdAt`: `Instant` (UTC)
- **Índices obrigatórios:**
  - Em `kie_snapshots`:
    - `idx_kie_snapshots_engine_version_unique`: `{ engineKey: 1, versionNumber: 1 }` (`unique: true`)
    - `idx_kie_snapshots_engine_version_desc`: `{ engineKey: 1, versionNumber: -1 }`
    - `idx_kie_snapshots_outbox_pending`: `{ "publicationDispatch.status": 1, "publicationDispatch.lastAttemptAt": 1 }`
  - Em `kie_idempotency_keys`:
    - `idx_kie_idempotency_keys_ttl_24h`: `{ createdAt: 1 }` (`expireAfter = "24h"`)
- **Migração / Retrocompatibilidade:** Documentos existentes em `kie_engines` que ainda não possuem `publishedVersionSequence` (`null` / `latestPublishedVersion = null`) recebem `publishedVersionSequence = 1` automaticamente na primeira execução do operador `$inc` do MongoDB 8, sem script de migração manual.

### 2.5 Impacto Frontend Angular 22+
- **Rotas (`kie-engines.routes.ts`):**
  - Adicionar rota *lazy-loaded* `/kie-engines/:engineKey/versions` apontando para `KieVersionsHistoryPageComponent`.
- **Componentes Smart (`pages/`) & Presentational (`ui/`):**
  - `pages/kie-versions-history/kie-versions-history.page.{ts,html,scss}`: página de histórico paginado de versões DMN com botão **Publicar Nova Versão**, modal de publicação, tabela histórica e gaveta *read-only* de inspeção.
  - Atualizações em `KieEngineDetailPageComponent` (atalho/CTA `Versões e Publicação` + exibição clicável de `latestPublishedVersion`) e `KieDmnEditorPageComponent` (atalho `Publicar / Versões`).
  - `ui/kie-publish-version-dialog/`: modal acessível para informar `releaseNotes`, exibindo resumo do rascunho (`vN`, decisões, tamanho KB), gerando UUID `Idempotency-Key` único por submissão no modal (reutilizado em retries de erro transitório) e disparando publicação.
  - `ui/kie-version-history-table/`: tabela com destaque de **Ativa (`latestPublishedVersion`)**, badge semântico do Outbox (`SENT`, `PENDING`, `FAILED`), truncamento legível + botão copiar `checksumSha256`, botão **Visualizar (Somente Leitura)** e botão **Simular no Sandbox** navegando para `/kie-engines/:engineKey/sandbox?target=PUBLISHED&version=<N>` (já consumido nativamente por `KieDmnSandboxPageComponent`).
  - `ui/kie-version-snapshot-drawer/`: gaveta modal *read-only* com alternância entre visualização gráfica DMN (reutilizando `DmnVisualEditorHostComponent` com `[readOnly]="true"`) e visualização somente leitura do XML `.dmn`, mantendo `aria-modal="true"` e fechamento via `Esc`.
  - Evolução pontual de `ui/dmn-visual-editor-host/`: adicionar `readonly readOnly = input<boolean>(false);` e repassar ao `DmnEditorLoaderService.openEditor({ readOnly: this.readOnly() })`.
- **Store / Service (`data/` & `models/`) & Signals:**
  - `models/kie-dmn-version.model.ts`: interfaces `KieDmnSnapshot`, `KieDmnVersionSummary`, `PublishKieDmnRequest`, `KieDmnDispatchStatus`.
  - `data/kie-versions-api.service.ts`: encapsula `POST /publish`, `GET /versions`, `GET /versions/latest`, `GET /versions/{versionNumber}` (`HttpClient`).
  - `data/kie-versions.store.ts`: serviço com `signal()` (`versions`, `page`, `size`, `totalElements`, `totalPages`, `selectedSnapshot`, `loadingList`, `loadingSnapshot`, `publishing`, `error`, `lastPublishedNotice`) e `computed()`.
- **UX, Erros & Acessibilidade:**
  - Todos os novos componentes com `ChangeDetectionStrategy.OnPush`, **zero** diretivas estruturais legadas (`*ngIf`/`*ngFor`/`NgModule`), estados explícitos `loading`/`empty`/`error` renderizando `ProblemDetailAlertComponent` (cobrindo `409 KIE_DRAFT_CONCURRENCY_CONFLICT`, `409 IDEMPOTENCY_CONFLICT`, `422 INVALID_DMN_MODEL`), foco gerenciado no diálogo/gaveta e captura de `Esc`. Preservar bundle inicial `< 310 kB`.

### 2.6 Requisitos Não Funcionais (Segurança, Performance, Observabilidade)
- **Segurança & Validação:** Antes de alocar `versionNumber`, `KieDmnPublicationService` revalida integralmente o XML do `kie_drafts` via `DmnModelValidatorPort` (`<= 512 KB`, bloqueio XXE/DTD `RN-014`, compilação DMN `>= 1` `<decision>`), impedindo falhas após incrementar a sequência e bloqueando qualquer snapshot corrompido antes do Kafka. Em `Idempotency-Key`, trim e validação de comprimento `<= 128` na borda REST.
- **Performance & Limites:** Leitura paginada (`size <= 100`, projeção sem `dmnXml` na listagem `/versions` via `KieDmnVersionSummaryResponse` para evitar trafegar até `512 KB` *N* vezes na tabela); timeout de produtor Kafka limitado pelas configurações de `application.yml` (`max.block.ms=3000`, `delivery.timeout.ms=5000`).
- **Observabilidade (Logs/Métricas/Tracing):** Logs estruturados no `KieDmnPublicationService` e `KieDmnPublicationOutboxRelay` com `correlationId`, `engineKey`, `versionNumber`, `eventId`, `dispatchStatus` e `checksumSha256` (**nunca** registrar o conteúdo literal do XML `.dmn`); métricas Micrometer `plataforma_decisao_kie_publications_total` (Counter, tag `engineKey`) e `plataforma_decisao_kie_outbox_dispatch_total` (Counter, tags `status`, `origin=immediate|scheduler`).

### 2.7 Decomposição em Tarefas Técnicas
- [x] **T1 — Backend Core, Domain & Application:** Criar `DmnSnapshotChecksum` no `decision-core`, modelos/portas/exceções de publicação em `kiedmn/domain/`, serviços `KieDmnPublicationService` e `KieDmnPublicationOutboxRelay` em `kiedmn/application/` (`0` violações hexagonais).
- [x] **T2 — Backend Persistence (MongoDB) & Messaging (Kafka):** Criar `KieDmnSnapshotDocument`, `KieIdempotencyKeyDocument`, `MongoKieEngineVersionSequenceAdapter`, `MongoKieDmnSnapshotRepositoryAdapter`, **`MongoKiePublishedSnapshotReaderAdapter`** (ativando `target=PUBLISHED` no Sandbox da `US-011`), `MongoKieIdempotencyStoreAdapter`, `KafkaKieDmnPublishedEventPublisherAdapter`, `KieDmnPublicationOutboxScheduler` e atualizar `KieEngineBeanConfig` + `application.yml` (`app.kafka.topics.kie-rules-published`).
- [x] **T3 — Backend REST Adapter & OpenAPI:** Criar `KieDmnPublicationController`, `KieDmnPublicationWebMapper` e DTOs request/response em `kiedmn/adapter/in/web/` com anotações OpenAPI e garantir mapeamento RFC 9457 (`409 IDEMPOTENCY_CONFLICT`, `405 METHOD_NOT_ALLOWED`, `404 KIE_SNAPSHOT_NOT_FOUND`).
- [x] **T4 — Frontend Angular (Models, Data, UI, Pages, Rotas):** Implementar `kie-dmn-version.model.ts`, `KieVersionsApiService`, `KieVersionsStore`, modal de publicação, tabela de versões, gaveta *read-only* (`[readOnly]="true"` no `DmnVisualEditorHostComponent`), página `/kie-engines/:engineKey/versions` e CTAs em `KieEngineDetailPageComponent` e `KieDmnEditorPageComponent`.
- [x] **T5 — Qualidade (Unitários, Mutação PITest/Stryker, Testcontainers, Playwright):** Testes unitários de `DmnSnapshotChecksum`, `KieDmnPublicationService`, relay/scheduler, `@WebMvcTest`, **`KieDmnPublicationControlPlaneIT`** (Testcontainers `mongo:8` + `apache/kafka:4.2.2`, incluindo validação de `POST /simulate` com `target=PUBLISHED` usando o snapshot real!), PITest `>= 80%` no `control-plane`/`decision-core`, Vitest + StrykerJS `>= 75%` e Playwright `e2e/kie-dmn-versions.spec.ts` (mock stateful).
- [x] **T6 — Documentação, CHANGELOG & Sync do Cofre:** Atualizar `contratos-rest-control-plane.md`, `apps/backend/README.md`, `apps/frontend/README.md`, `CHANGELOG.md`, `EP-003`, mover história para `concluidas/` e atualizar `estado-sessao.md`.

---

## Camada 3 — Qualidade e Casos de Teste BDD (`garantir-qualidade`)

### 3.1 Cenários BDD (Gherkin)

```gherkin
Funcionalidade: Publicação Imutável de Snapshots DMN com Embedded Outbox e Kafka
  Como Analista de Regras de Negócio (PER-01)
  Quero congelar o rascunho .dmn em versões sequenciais imutáveis e distribuí-las via Kafka dedicado
  Para garantir auditabilidade histórica, reprodutibilidade no Sandbox e consumo seguro pelos runtimes KIE

  Cenário: CT-01 — Publicação sequencial v1/v2 com checksum SHA-256 e envio ao tópico Kafka DMN
    Dado que existe um motor DMN "credito-scorecard-dmn" com rascunho ".dmn" válido salvo na versão 0
    Quando solicito a publicação da versão esperada 0 com notas "Versão inicial Scorecard"
    Então o Control Plane grava o snapshot imutável "versionNumber = 1" com checksum SHA-256 de 64 caracteres em "kie_snapshots"
    E retorna HTTP 201 com header Location "/api/v1/kie-engines/credito-scorecard-dmn/versions/1"
    E atualiza "basedOnVersion = 1" no rascunho e "latestPublishedVersion = 1" em "kie_engines"
    E envia o evento ao tópico "plataforma-decisao.kie.rules.published.v1" com partition key "credito-scorecard-dmn" e dispatchStatus "SENT"

  Cenário: CT-02 — Replay idempotente (200 OK), conflito de Idempotency-Key (409) e lock otimista (409)
    Dado que a versão 1 de "credito-scorecard-dmn" foi publicada com a Idempotency-Key "idem-100" e releaseNotes "Notas v1"
    Quando reenvio a mesma requisição de publicação com a mesma Idempotency-Key "idem-100"
    Então o sistema retorna HTTP 200 com o snapshot da versão 1 sem criar nova versão
    Mas se eu reutilizar a Idempotency-Key "idem-100" com releaseNotes divergentes
    Então o sistema rejeita com HTTP 409 código "IDEMPOTENCY_CONFLICT"
    E se eu enviar expectedDraftVersion diferente da versão atual do rascunho em "kie_drafts"
    Então o sistema rejeita com HTTP 409 código "KIE_DRAFT_CONCURRENCY_CONFLICT"

  Esquema do Cenário: CT-03 — Bloqueios pré-publicação sem incrementar versão publicada (RN-006, RN-014)
    Dado que o motor "credito-scorecard-dmn" encontra-se no estado "<situacaoRascunho>"
    Quando tento publicar o rascunho DMN
    Então a publicação é bloqueada com HTTP <statusHttp> e código "<codigoErro>"
    E o contador "publishedVersionSequence" em "kie_engines" permanece inalterado

    Exemplos:
      | situacaoRascunho               | statusHttp | codigoErro               |
      | sem rascunho salvo             | 404        | KIE_DRAFT_NOT_FOUND      |
      | rascunho XML acima de 512 KB   | 400        | DMN_PAYLOAD_TOO_LARGE    |
      | rascunho com declaração XXE    | 400        | DMN_SECURITY_VIOLATION   |
      | rascunho DMN estrutural inválido | 422      | INVALID_DMN_MODEL        |

  Cenário: CT-04 — Imutabilidade estrita de snapshots publicados (405) e consultas paginadas (RN-006)
    Dado que "credito-scorecard-dmn" possui as versões publicadas 1 e 2
    Quando consulto a listagem paginada "/api/v1/kie-engines/credito-scorecard-dmn/versions", "/latest" e "/versions/1"
    Então a listagem retorna v2 antes de v1 sem trafegar o XML completo na projeção de resumo
    E as rotas "/versions/latest" e "/versions/1" retornam os respectivos snapshots autocontidos com seus SHA-256
    Mas quando tento enviar requisição PUT, PATCH ou DELETE para "/api/v1/kie-engines/credito-scorecard-dmn/versions/1"
    Então o Control Plane recusa com HTTP 405 código "METHOD_NOT_ALLOWED"

  Cenário: CT-05 — Resiliência via Embedded Outbox quando Kafka estiver indisponível
    Dado que o broker Apache Kafka está temporariamente indisponível no momento da publicação de "credito-scorecard-dmn"
    Quando solicito a publicação de uma versão válida
    Então o snapshot é gravado atomicamente em "kie_snapshots" com "publicationDispatch.status = PENDING" e retorna HTTP 201
    Quando o Kafka volta a ficar disponível e o relay do Outbox executa nova tentativa
    Então o evento é publicado no tópico "plataforma-decisao.kie.rules.published.v1" reutilizando exatamente o mesmo "eventId"
    E o snapshot é atualizado para "publicationDispatch.status = SENT"

  Cenário: CT-06 — Sandbox DMN em modo PUBLISHED e preservação da sequência após editar metadados
    Dado que a v1 foi publicada e posteriormente o rascunho foi alterado no Editor DMN e os metadados do motor foram atualizados
    Quando executo simulação Sandbox em "target = PUBLISHED" para "versionNumber = 1"
    Então o resultado reflete exclusivamente a lógica congelada da v1 via MongoKiePublishedSnapshotReaderAdapter
    E ao publicar o novo rascunho alterado, a versão gerada segue a sequência estrita como v2 sem regressão de sequência

  Cenário: CT-07 — Histórico no Portal, gaveta somente leitura acessível e salto direto ao Sandbox DMN
    Dado que o Analista acessa a página de histórico de versões de um motor DMN no Portal
    Quando abre o diálogo de publicação, informa notas e confirma a publicação
    Então a nova versão aparece na tabela com destaque de "Versão ativa" e status Outbox "SENT"
    E ao acionar "Visualizar", a gaveta somente leitura abre com diagrama DMN bloqueado para edição e aba XML, fechando via tecla "Esc"
    E ao acionar "Simular no Sandbox", navega diretamente para "/kie-engines/{engineKey}/sandbox?target=PUBLISHED&version={n}"

  Cenário: CT-08 — Segregação total do domínio nativo (RN-013) e conformidade LGPD nos logs
    Dado que utilizo as rotas e coleções de publicação DMN (/api/v1/kie-engines/*/publish e /versions*)
    Então as coleções nativas "engines", "rule_snapshots" e "idempotency_keys" permanecem intocadas
    E os logs de aplicação registram "engineKey", "versionNumber", "eventId" e "checksumSha256" sem imprimir conteúdo XML ou payloads
```

### 3.2 Matriz de Rastreabilidade
| Critério de Aceite | Regra de Negócio | Casos de Teste (`CT`) | Camada de Verificação |
| :---: | :---: | :---: | :--- |
| `CA-01` Publicação atômica, sequência, SHA-256 e bloqueios | `RN-006`, `RN-014` | `CT-01`, `CT-03` | `DmnSnapshotChecksumTest`, `KieDmnPublicationServiceTest`, `KieDmnPublicationControlPlaneIT` |
| `CA-02` Idempotência `Idempotency-Key` e concorrência otimista | `RN-006`, `RN-013` | `CT-02` | `KieDmnPublicationServiceTest`, `KieDmnPublicationControllerTest`, `KieDmnPublicationControlPlaneIT` |
| `CA-03` Imutabilidade (`405`) e consultas `/versions*` | `RN-006` | `CT-04`, `CT-06` | `KieDmnPublicationControllerTest`, `KieDmnPublicationControlPlaneIT` |
| `CA-04` Embedded Outbox (`PENDING -> SENT`) e Kafka dedicado | `RN-007`, `RN-014`, `RN-015` | `CT-01`, `CT-05`, `CT-08` | `KieDmnPublicationOutboxRelayTest`, `KafkaKieDmnPublishedEventPublisherAdapterTest`, `KieDmnPublicationControlPlaneIT` |
| `CA-05` Portal histórico, gaveta *read-only* e Sandbox `PUBLISHED` | `RN-006`, `RN-013`, `RN-014` | `CT-06`, `CT-07` | Vitest (`kie-versions*.spec.ts`, `dmn-visual-editor-host.component.spec.ts`), StrykerJS, `e2e/kie-dmn-versions.spec.ts` |

### 3.3 Alvos de Qualidade e Mutação
- **Backend Java 25 (`decision-core` + `control-plane`):** pureza hexagonal (`0` imports proibidos em `decision-core` e `kiedmn/{domain,application}`), `100%` testes unitários e Testcontainers (`mongo:8` + `apache/kafka:4.2.2`) passando, e **mutation score >= 80%** no PITest para `decision-core` e `control-plane`.
- **Frontend Angular 22.3 (`features/kie-engines/`):** `100%` componentes `OnPush`, `0` diretivas legadas, bundle inicial `< 310 kB`, Vitest `100%` verde, **mutation score >= 75%** no StrykerJS nos arquivos novos/alterados da `US-012` e Playwright E2E `100%` verde em modo mock *stateful*.

---

## Camada 4 — Registro de Entrega e Sincronização (`escrever-documentacao`)

### 4.1 Checklist Definition of Done (DoD)
- [x] Publicação DMN, Embedded Outbox, Kafka e UI de versões implementados
- [x] Testes unitários verdes, mutação (PITest/Stryker) e Testcontainers (MongoDB 8 + Kafka 4.2.2) aprovados
- [x] Contratos REST/Kafka e documentação do projeto sincronizados

### 4.2 Evidências e Documentos Atualizados
- **Comandos executados / Scores:**
  - **Pureza Hexagonal (PowerShell `Select-String`):** `HEXAGONAL_VIOLATIONS=0` em `decision-core/src/main/java` e nos pacotes `{domain,application}` de `engine/` e `kiedmn/` no `control-plane`.
  - **Testes Unitários & WebMvc (`.\mvnw.cmd test` com JDK 25):** `decision-core` **`52/52`**, `control-plane` **`198/198`** e `engine-runtime` **`40/40`** (`0` falhas, `0` erros, `0` skips).
  - **Testes de Mutação PITest (`.\mvnw.cmd -pl decision-core,control-plane test-compile org.pitest:pitest-maven:mutationCoverage`):**
    - `decision-core`: **83%** *mutation score* (`231/279` mortos, Line Coverage `654/691 = 95%`, *test strength* `84%`).
    - `control-plane`: **87%** *mutation score* (`524/605` mortos, Line Coverage `1350/1362 = 99%`, *test strength* `87%`).
  - **Testes de Integração Testcontainers (`docker desktop start; .\mvnw.cmd verify; docker desktop stop` com `mongo:8` + `apache/kafka:4.2.2` reais):** **`311/311` testes passando** (`52` + `198` + `40` unitários e `20` ITs no `control-plane` incluindo `KieDmnPublicationControlPlaneIT` + `1` `EngineRuntimeIT`), `0` falhas, `0` erros, `0` skips.
  - **Auditoria Angular 22.3 (`features/kie-engines/`):** `KIE_COMPONENTS=12`, `MISSING_ONPUSH=0`, `LEGACY_DIRECTIVES=0`.
  - **Testes Unitários Frontend (`npm.cmd test` / `Vitest`):** **`61/61` arquivos / `149/149` testes passando** (`0` falhas, `0` skips).
  - **Build de Produção (`npm.cmd run build`):** chunk inicial **`295.05 kB`** (`main` `290.99 kB`, `styles` `4.06 kB` / `81.09 kB` transfer) < `310 kB`, e chunk *lazy-loaded* dedicado `kie-versions-history-page` em **`34.36 kB`** (`8.38 kB` transfer).
  - **Testes de Mutação StrykerJS (`npx.cmd stryker run --concurrency 2 --dryRunTimeoutMinutes 3 --mutate ...` nos 8 arquivos da `US-012`):** **`86,01%`** total / **`86,62%`** cobertos (`369` mortos, `57` sobreviventes, `3` sem cobertura, `116` erros TS filtrados; todos os arquivos entre `80,00%` e `94,12%`).
  - **Playwright E2E (`npx.cmd playwright test` em Chromium, mock *stateful*):** **`14/14` passando** (`42.2s`, `0` falhas, `0` skips), incluindo `e2e/kie-dmn-versions.spec.ts` (`CT-07..CT-08`, `3.3s`).
- **Arquivos atualizados no Projeto / Cofre:** [contratos-rest-control-plane.md](../../docs/contratos-rest-control-plane.md), [EP-003](../../contexto/epicos/EP-003-motor-decisao-apache-kie-dmn.md), [README.md](../../README.md), [apps/backend/README.md](../../apps/backend/README.md), [apps/frontend/README.md](../../apps/frontend/README.md), [CHANGELOG.md](../../CHANGELOG.md), [estado-sessao.md](../../contexto/estado-sessao.md) e [US-012](./US-012-publicacao-imutavel-dmn-outbox-kafka.md).
