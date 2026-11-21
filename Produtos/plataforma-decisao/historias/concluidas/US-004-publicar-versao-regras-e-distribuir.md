---
id: US-004
epico: EP-001
titulo: "Publicar versão imutável de regras e distribuir evento via Kafka"
status: concluida
prioridade: alta
regras_negocio: [RN-002, RN-006, RN-007]
adrs: [ADR-0001, ADR-0002]
atualizado_em: 2026-11-21
tags: [historia, control-plane, publicacao, kafka]
---

# US-004 — Publicar versão imutável de regras e distribuir evento via Kafka

> **História Evolutiva em 4 Camadas:** Consulte [quality-gates.md](../../../../vault/04-qualidade/quality-gates.md) para validar DoR e DoD.

---

## Camada 1 — Visão de Negócio (`criar-historia-negocio`)

### 1.1 Contexto e Valor de Negócio
Para que os motores isolados em execução passem a aplicar uma regra validada no Sandbox sem necessidade de reiniciar ou refazer deploy de containers, o Portal precisa gerar um **snapshot imutável e versionado** e notificar imediatamente os containers interessados via Kafka.

### 1.2 Narrativa da História
- **Como** Analista de Regras de Negócio (`PER-01`)
- **Quero** publicar o rascunho atual de um motor gerando uma versão numerada e imutável
- **Para que** todas as instâncias isoladas daquele motor recebam e ativem a nova regra automaticamente em segundos, mantendo histórico auditável.

### 1.3 Regras de Negócio Vinculadas
*(Registradas em [regras-negocio.md](../../contexto/regras-negocio.md))*
- `RN-002`: O motor deve ter contrato mínimo válido (ao menos 1 entrada e 1 saída) antes da publicação.
- `RN-006`: Versões publicadas são imutáveis, sequenciais (`1, 2, 3...`) e exigem ao menos 1 regra válida.
- `RN-007`: O evento de publicação carrega o `engineKey` para que apenas os containers daquele motor o apliquem.

### 1.4 Critérios de Aceite de Negócio
- `CA-01`: Ao acionar "Publicar" em um motor com rascunho válido, o Control Plane cria um snapshot `PUBLISHED` com o próximo número de versão (`v1`, `v2`...) e data/hora de publicação.
- `CA-02`: O Control Plane publica um evento no Kafka contendo o snapshot completo (ou referência + versão) identificado pelo `engineKey`.
- `CA-03`: Tentativas de publicar rascunho vazio (0 regras) ou de editar uma versão já publicada são bloqueadas (`RN-006`).
- `CA-04`: O Portal exibe o histórico de versões publicadas do motor, destacando qual é a versão ativa atual.

### 1.5 Escopo, Fora de Escopo e Dependências
- **Inclui:** Publicação imutável no MongoDB, histórico de versões no Portal e publicação do evento Kafka de distribuição.
- **Não inclui (fora de escopo desta fatia):** Recepção no container runtime (`US-005`) e rollback com 1 clique.
- **Dependências:** `US-002` (rascunho de tabela de decisão).

---

## Camada 2 — Refinamento Técnico / Engenharia de Software (`refinar-historia-tecnica`)

### 2.1 Análise de Impacto Arquitetural
- **Decisões Arquiteturais / ADRs:** [ADR-0001](../../contexto/adrs/ADR-0001-arquitetura-multimodulo-control-execution-plane.md) (`control-plane` produtor Kafka) e [ADR-0002](../../contexto/adrs/ADR-0002-modelo-regras-outbox-fanout-runtime.md) (Embedded Outbox em `rule_snapshots` para MongoDB standalone, sequenciamento atômico `$inc`/`$max` e snapshot autocontido com `contractSnapshot` + `checksumSha256`).
- **Módulo `decision-core` (Java 25 puro):**
  - Pacote `com.plataformadecisao.core.publication`:
    - `RuleSnapshotChecksum`: calcula SHA-256 canônico (`MessageDigest`) sobre representação determinística ordenada de `EngineContract + RuleDefinition`, garantindo verificação de integridade ponta a ponta entre publicação e runtime.
- **Módulo `control-plane` (Spring Boot 4.2.0 `:8080`, novo bounded context `com.plataformadecisao.controlplane.publication`):**
  - **Dependência adicionada ao `control-plane/pom.xml`:** `spring-boot-starter-kafka` (com `spring-kafka-test` e `org.testcontainers:testcontainers-kafka` + imagem `apache/kafka:4.2.2` para `*IT.java`).
  - `domain/model`: `RuleSnapshot` (estritamente imutável, sem métodos de alteração — `RN-006`), `RuleVersionSummary`, `PublicationDispatch` (`eventId`, `status`: `PENDING` | `SENT` | `FAILED`, `attempts`, `lastAttemptAt`, `publishedToKafkaAt`, `lastError`).
  - `domain/exception`: `EmptyRuleSetPublicationException` (`RN-006`), `IdempotencyConflictException` (`IDEMPOTENCY_CONFLICT`).
  - `domain/port/in`: `PublishRuleVersionUseCase`, `ListPublishedVersionsUseCase`, `GetPublishedVersionUseCase`, `GetLatestPublishedVersionUseCase`.
  - `domain/port/out`: `RuleSnapshotRepositoryPort` (implementa também `PublishedSnapshotReaderPort` introduzida na `US-003`), `EngineVersionSequencePort` (incrementa `publishedVersionSequence` via `$inc` e atualiza `latestPublishedVersion` via `$max` na coleção `engines`), `RulePublishedEventPublisherPort`, `PublicationOutboxPort`, `IdempotencyStorePort`.
  - `application/service`:
    - `RulePublicationService`: valida `RN-002` (`engine.hasValidContractForPublication()`), `RN-006` (rascunho possui `>= 1` regra válida e habilitada), `RN-003` (rascunho compatível com o contrato atual), verifica `expectedDraftVersion` (controle otimista) e `Idempotency-Key`, aloca o próximo número sequencial (`1, 2, 3...`), persiste o `RuleSnapshot` com `publicationDispatch.status = PENDING`, atualiza `basedOnVersion` em `rule_drafts` e aciona o relay imediato.
    - `RulePublicationOutboxRelay`: tenta envio imediato ao Kafka e possui varredura agendada (`@Scheduled`) para reenviar registros `PENDING` (com backoff e marcação `FAILED` após limite configurável, preservando sempre o mesmo `eventId`).
  - `adapter/out/messaging`: `KafkaRulePublishedEventPublisherAdapter` (`KafkaTemplate<String, RulePublishedEventEnvelope>`).
  - `adapter/out/persistence`: `RuleSnapshotDocument`, `SpringDataRuleSnapshotRepository`, `IdempotencyKeyDocument`, `MongoRuleSnapshotRepositoryAdapter`, `MongoEngineVersionSequenceAdapter`.
  - `adapter/in/web`: `RulePublicationController`.
- **Módulo Frontend (`Produtos/plataforma-decisao/apps/frontend/src/app/features/versions/`):**
  - Fluxo de publicação com confirmação, histórico de versões publicadas, visualizador *read-only* de snapshot e integração com Sandbox (`US-003`).

---

### 2.2 Contratos REST (OpenAPI)
**Headers padrão:** `Content-Type: application/json`, `X-Correlation-Id`, `Idempotency-Key` (UUID recomendado no `POST /publish` para proteção contra duplo clique) e `X-Actor-Id` (opcional para `publishedBy`).

| Método e Rota | Request DTO | Response (`2xx`) | Erros (`ProblemDetail`) | Idempotência |
| :--- | :--- | :--- | :--- | :--- |
| `POST /api/v1/engines/{engineKey}/publish` | `PublishRuleRequest` | `201 Created` (`RuleSnapshotResponse` + `Location`) ou `200 OK` (replay de `Idempotency-Key`) | `400`, `404`, `409`, `422` | Sim (via `Idempotency-Key` por 24h) |
| `GET /api/v1/engines/{engineKey}/versions?page=0&size=20` | `—` | `200 OK` (`PagedResponse<RuleVersionSummaryResponse>`) | `400`, `404`, `422` | Sim (leitura) |
| `GET /api/v1/engines/{engineKey}/versions/latest` | `—` | `200 OK` (`RuleSnapshotResponse`) | `404`, `422` | Sim (leitura — usado também pelo bootstrap do `engine-runtime` na `US-005`) |
| `GET /api/v1/engines/{engineKey}/versions/{versionNumber}` | `—` | `200 OK` (`RuleSnapshotResponse` *read-only*) | `400`, `404`, `422` | Sim (leitura imutável) |

> **Imutabilidade na borda REST (`RN-006`):** não existem endpoints `PUT`, `PATCH` ou `DELETE` para `/api/v1/engines/{engineKey}/versions/{versionNumber}` (chamadas retornam `405 Method Not Allowed`).

#### Exemplo `POST /api/v1/engines/elegibilidade-credito/publish` (`PublishRuleRequest`)
```json
{
  "expectedDraftVersion": 1,
  "releaseNotes": "Ajuste de corte de score para 750 no segmento PF."
}
```

#### Exemplo Response `201 Created` (`RuleSnapshotResponse`)
- Header: `Location: /api/v1/engines/elegibilidade-credito/versions/3`
```json
{
  "id": "01934c50-9a10-7000-8b33-7f1e01c2d3e4",
  "engineKey": "elegibilidade-credito",
  "versionNumber": 3,
  "contractSnapshot": {
    "inputFields": [
      { "name": "idade", "type": "NUMBER", "required": true, "description": "Idade em anos" },
      { "name": "scoreCredito", "type": "NUMBER", "required": true, "description": "Score 0-1000" }
    ],
    "outputFields": [
      { "name": "aprovado", "type": "BOOLEAN", "description": "Aprovado" },
      { "name": "motivo", "type": "STRING", "description": "Justificativa" }
    ]
  },
  "ruleType": "DECISION_TABLE",
  "hitPolicy": "PRIORITY",
  "rules": [
    {
      "id": "regra-vip-score-alto",
      "order": 0,
      "priority": 100,
      "description": "Aprovação automática",
      "enabled": true,
      "conditions": [
        { "field": "scoreCredito", "operator": "GREATER_OR_EQUAL", "value": 750 }
      ],
      "outputs": { "aprovado": true, "motivo": "APROVADO_SCORE_ALTO" }
    }
  ],
  "defaultOutput": { "aprovado": false, "motivo": "SEM_REGRA_APLICAVEL" },
  "checksumSha256": "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
  "releaseNotes": "Ajuste de corte de score para 750 no segmento PF.",
  "publicationStatus": "SENT",
  "publishedBy": "analista.credito",
  "publishedAt": "2026-11-20T19:00:00Z"
}
```

#### Mapeamento de Erros (`ProblemDetail` — RFC 9457)
| Status | `code` | Cenário |
| :--- | :--- | :--- |
| `400 Bad Request` | `VALIDATION_ERROR` | `expectedDraftVersion` nulo/negativo, `versionNumber <= 0` na URL, `releaseNotes > 500` ou `page`/`size` inválidos |
| `404 Not Found` | `ENGINE_NOT_FOUND` | `engineKey` não cadastrado |
| `404 Not Found` | `DRAFT_NOT_FOUND` | Tentativa de publicar motor sem rascunho criado |
| `404 Not Found` | `SNAPSHOT_NOT_FOUND` | Motor sem versão publicada (`/versions/latest`) ou `versionNumber` inexistente |
| `409 Conflict` | `OPTIMISTIC_LOCK_CONFLICT` | `expectedDraftVersion` diverge da versão atual do rascunho em `rule_drafts` |
| `409 Conflict` | `IDEMPOTENCY_CONFLICT` | Mesma `Idempotency-Key` reutilizada com `expectedDraftVersion` ou `releaseNotes` diferente |
| `422 Unprocessable Entity` | `RN-002` | Motor não possui ao menos 1 campo de entrada e 1 campo de saída válidos |
| `422 Unprocessable Entity` | `RN-003` | Rascunho contém referência incompatível com o contrato atual do motor |
| `422 Unprocessable Entity` | `RN-006` | Rascunho não possui ao menos 1 regra válida/ativa (`0` regras habilitadas) |

---

### 2.3 Mensageria Kafka (KRaft)
- **Tópico produzido:** `plataforma-decisao.rules.published.v1`
- **Tópicos consumidos:** N/A na `US-004` *(consumido em modo fan-out pelo `engine-runtime` na `US-005`)*.
- **Partition Key:** `engineKey` (`RN-007` — garante ordenação estrita das versões `v1 -> v2 -> v3` por motor).
- **Headers Kafka:** `eventId` (UUID), `eventType=plataforma-decisao.rules.published`, `correlationId`, `engineKey`, `contentType=application/json`.
- **Configuração de Produtor Kafka 4.x:** `acks=all`, `enable.idempotence=true`, `retries=5`, serialização JSON via Jackson 3 (`JsonMapper`).
- **Estratégia de Retry / DLT:** falhas de envio no produtor permanecem em `publicationDispatch.status = PENDING` para retentativa automática pelo `RulePublicationOutboxRelay`; DLT do tópico (`plataforma-decisao.rules.published.v1-dlt`) é configurada no lado consumidor (`US-005`).
- **Idempotência / Outbox (ADR-0002):** Embedded Outbox no documento `rule_snapshots` (`publicationDispatch`) para garantir atomicidade em MongoDB standalone sem transações multi-documento; o relay reutiliza exatamente o mesmo `eventId` em qualquer retentativa.

#### Envelope JSON Publicado em `plataforma-decisao.rules.published.v1`
```json
{
  "eventId": "01934c50-aa20-7000-9d11-112233445566",
  "eventType": "plataforma-decisao.rules.published",
  "eventVersion": "1.0",
  "occurredAt": "2026-11-20T19:00:00Z",
  "source": "control-plane",
  "correlationId": "8f2c1a90-4a12-4c11-9d21-10f03e220001",
  "aggregateId": "elegibilidade-credito",
  "payload": {
    "snapshotId": "01934c50-9a10-7000-8b33-7f1e01c2d3e4",
    "engineKey": "elegibilidade-credito",
    "versionNumber": 3,
    "checksumSha256": "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
    "releaseNotes": "Ajuste de corte de score para 750 no segmento PF.",
    "publishedBy": "analista.credito",
    "publishedAt": "2026-11-20T19:00:00Z",
    "contractSnapshot": {
      "inputFields": [
        { "name": "idade", "type": "NUMBER", "required": true, "description": "Idade em anos" },
        { "name": "scoreCredito", "type": "NUMBER", "required": true, "description": "Score 0-1000" }
      ],
      "outputFields": [
        { "name": "aprovado", "type": "BOOLEAN", "description": "Aprovado" },
        { "name": "motivo", "type": "STRING", "description": "Justificativa" }
      ]
    },
    "ruleDefinition": {
      "ruleType": "DECISION_TABLE",
      "hitPolicy": "PRIORITY",
      "rules": [
        {
          "id": "regra-vip-score-alto",
          "order": 0,
          "priority": 100,
          "description": "Aprovação automática",
          "enabled": true,
          "conditions": [
            { "field": "scoreCredito", "operator": "GREATER_OR_EQUAL", "value": 750 }
          ],
          "outputs": { "aprovado": true, "motivo": "APROVADO_SCORE_ALTO" }
        }
      ],
      "defaultOutput": { "aprovado": false, "motivo": "SEM_REGRA_APLICAVEL" }
    }
  }
}
```

---

### 2.4 Modelagem MongoDB
- **Banco:** `plataforma_decisao_db`
- **Coleção Nova 1 — `rule_snapshots` (`RuleSnapshotDocument`):**
  - `_id`: `String` (UUID)
  - `engineKey`: `String`
  - `versionNumber`: `Integer` (`>= 1`, sequencial por `engineKey`)
  - `contractSnapshot`: subdocumento `{ inputFields, outputFields }` congelado no momento da publicação
  - `ruleType`, `hitPolicy`, `rules`, `defaultOutput` (congelados da tabela publicada)
  - `checksumSha256`: `String`
  - `releaseNotes`: `String` (nullable)
  - `publishedAt`: `Instant` UTC
  - `publishedBy`: `String` (nullable)
  - `publicationDispatch`: `{ eventId: String, status: String ("PENDING"|"SENT"|"FAILED"), attempts: int, lastAttemptAt: Instant, publishedToKafkaAt: Instant, lastError: String }`
  - **Índices Obrigatórios:**
    - `{ engineKey: 1, versionNumber: 1 }` (`unique: true`, nome `idx_rule_snapshots_engine_version_unique`)
    - `{ engineKey: 1, versionNumber: -1 }` (nome `idx_rule_snapshots_engine_version_desc`)
    - `{ "publicationDispatch.status": 1, "publicationDispatch.lastAttemptAt": 1 }` (nome `idx_rule_snapshots_outbox_pending`)
- **Coleção Nova 2 — `idempotency_keys` (`IdempotencyKeyDocument`):**
  - `_id`: `String` (`engineKey + ":" + idempotencyKey`)
  - `requestHash`: `String`, `snapshotId`: `String`, `versionNumber`: `Integer`, `createdAt`: `Instant` UTC
  - **Índice TTL Obrigatório:** `{ createdAt: 1 }` (`expireAfterSeconds: 86400`, nome `idx_idempotency_keys_ttl_24h`).
- **Coleções Existentes Atualizadas (Retrocompatíveis):**
  - `engines` (`US-001`): adiciona campo `publishedVersionSequence: Integer` (tratado como `0` quando ausente em documentos antigos) incrementado atomicamente via `findAndModify` (`$inc: { publishedVersionSequence: 1 }`) e atualiza `latestPublishedVersion` via `$max`.
  - `rule_drafts` (`US-002`): atualiza `basedOnVersion = versionNumber` após publicação sem remover o rascunho.

---

### 2.5 Impacto Frontend Angular 22+
- **Rotas (lazy-loaded):**
  - `/engines/:engineKey/versions` (`VersionsHistoryPageComponent`) — acessível pelo detalhe do motor (`/engines/:engineKey`) e pela barra superior do editor de regras (`/engines/:engineKey/rules`).
- **Componentes Smart (`pages/`) & Presentational (`ui/`):**
  - **Page:** `VersionsHistoryPageComponent`.
  - **UI (`features/versions/ui/`):**
    - `PublishVersionDialogComponent` (modal acessível com campo opcional `releaseNotes`, resumo de regras ativas vs desabilitadas e envio com `Idempotency-Key` gerado por tentativa).
    - `VersionHistoryTableComponent` (exibe `vN`, badge `"Versão ativa"` na maior versão, autor, data UTC formatada, status de distribuição `SENT`/`PENDING`/`FAILED` e botão `"Simular no Sandbox"`).
    - `VersionSnapshotDrawerComponent` (visualizador estritamente *read-only* do contrato e regras da versão `vN` selecionada).
- **Store / Service (`data/`) & Signals:**
  - `VersionsApiService` usando `inject(HttpClient)`.
  - `VersionsStore` gerenciando `versions`, `selectedSnapshot`, `pagination`, `loading`, `publishing`, `error` (`ProblemDetail | null`) e `activeVersionNumber` (`computed()`).
- **UX, Erros & Acessibilidade:**
  - Modal de confirmação com *focus trap*, tecla `Esc` para fechar e bloqueio do botão `"Publicar"` durante requisição (`publishing()`).
  - Atualiza `EnginesStore` / badge de versão publicada na tela de detalhe e listagem após publicar.
  - Exibição acessível (`role="alert"`) de `ProblemDetailAlertComponent` caso a publicação seja bloqueada (`RN-006` rascunho vazio ou `409` conflito otimista).

---

### 2.6 Requisitos Não Funcionais (Segurança, Performance, Observabilidade)
- **Segurança & Validação:** validação de `RN-002`, `RN-003`, `RN-006` antes de incrementar sequência; imutabilidade garantida em banco (nenhum método `update`/`delete` em `RuleSnapshotRepositoryPort`) e na borda REST; `checksumSha256` impede adulteração acidental do snapshot.
- **Performance & Limites:** payload completo do evento Kafka `< 512 KB` (garantido pelos limites da `US-001` e `US-002`); publicação e entrega no Kafka esperadas em `< 500 ms` (atendendo folgadamente `OBJ-01 < 5s`).
- **Observabilidade (Logs/Métricas/Tracing):** métricas Micrometer `plataforma_decisao_publications_total{engineKey,status}` e gauge `plataforma_decisao_outbox_pending`; headers `correlationId` e `eventId` propagados do HTTP para a mensagem Kafka e registrados em SLF4J.

---

### 2.7 Decomposição em Tarefas Técnicas
- [x] **T1 — Checksum (`decision-core`) & Domínio/Aplicação (`control-plane`):** implementar `RuleSnapshotChecksum` no `decision-core`, modelo imutável `RuleSnapshot`, `RulePublicationService` e `RulePublicationOutboxRelay` no `control-plane` (integrando `PublishedSnapshotReaderPort` da `US-003`).
- [x] **T2 — Persistência & Mensageria Kafka (`control-plane`):** adicionar `spring-boot-starter-kafka`, criar `RuleSnapshotDocument`, `IdempotencyKeyDocument`, índices obrigatórios, `$inc`/`$max` em `engines`, `KafkaRulePublishedEventPublisherAdapter` (`acks=all`, `enable.idempotence=true`) e `application*.yml` com propriedades Kafka.
- [x] **T3 — Camada Web REST (`control-plane`):** implementar `RulePublicationController` (`/publish`, `/versions`, `/versions/latest`, `/versions/{versionNumber}`), DTOs, mapeamento de `ProblemDetail` (`RN-006`, `IDEMPOTENCY_CONFLICT`) e OpenAPI.
- [x] **T4 — Frontend Angular 22+ (`features/versions/`):** implementar `VersionsApiService`, `VersionsStore`, `VersionsHistoryPageComponent`, `PublishVersionDialogComponent`, `VersionSnapshotDrawerComponent` e integração de navegação com `US-001`/`US-003`.
- [x] **T5 — Qualidade Completa:** cenários BDD na Camada 3 (DoR), unitários + PITest (`>= 80%`), integração com Testcontainers (`MongoDBContainer` + `KafkaContainer("apache/kafka:4.2.2")` + `Awaitility` validando evento no tópico), Vitest + StrykerJS (`>= 75%`) e Playwright E2E.
- [x] **T6 — Documentação & Sync do Cofre:** atualizar OpenAPI/AsyncAPI em `docs/`, READMEs, `CHANGELOG.md` e Camada 4 da `US-004`.

---

## Camada 3 — Qualidade e Casos de Teste BDD (`garantir-qualidade`)

### 3.1 Cenários BDD (Gherkin)
```gherkin
Funcionalidade: Publicação imutável de versão de regras e distribuição via Kafka

  Contexto:
    Dado que o motor "elegibilidade-credito" está cadastrado com contrato mínimo válido (RN-002)
      E possui um rascunho (DRAFT) válido na versão de controle 1 com ao menos 1 regra habilitada

  Cenário: CT-01 - Publicar primeira versão de regras gerando snapshot v1, checksum SHA-256 e evento Kafka (RN-002, RN-006, RN-007, CA-01, CA-02)
    Dado que o motor "elegibilidade-credito" ainda não possui versões publicadas
    Quando o analista aciona a publicação informando "expectedDraftVersion = 1" e "releaseNotes = Versão inicial PF"
    Então a publicação retorna status 201 com header Location "/api/v1/engines/elegibilidade-credito/versions/1"
    E o snapshot "v1" é gravado em "rule_snapshots" com "contractSnapshot" congelado e "checksumSha256" válido
    E o motor passa a registrar "latestPublishedVersion = 1" e o rascunho atualiza "basedOnVersion = 1" sem ser apagado
    E um evento com "engineKey = elegibilidade-credito" e "versionNumber = 1" é publicado no tópico "plataforma-decisao.rules.published.v1" com partition key "elegibilidade-credito"

  Cenário: CT-02 - Publicar versões sequenciais e consultar histórico e snapshot read-only (RN-006, CA-04)
    Dado que o motor "elegibilidade-credito" já possui as versões publicadas "1" e "2"
    Quando o analista publica uma nova alteração do rascunho
    Então a nova versão recebe automaticamente o número sequencial "3"
    E a consulta de histórico lista as versões em ordem decrescente destacando "3" como versão ativa
    E a consulta a "/versions/1" e "/versions/latest" retorna os respectivos snapshots imutáveis

  Esquema do Cenário: CT-03 - Recusar publicação de rascunho sem regras ativas ou com contrato inválido (RN-002, RN-006, CA-03)
    Dado que o motor "elegibilidade-credito" se encontra na condição "<condicaoBloqueio>"
    Quando o analista tenta publicar uma nova versão
    Então a publicação deve ser recusada com status <statusHttp> e código "<codigoErro>"
    E nenhuma nova versão deve ser criada em "rule_snapshots" nem publicada no Kafka

    Exemplos:
      | condicaoBloqueio                                           | statusHttp | codigoErro       |
      | rascunho existente com 0 regras (lista vazia)              | 422        | RN-006           |
      | rascunho existente apenas com regras disabled (enabled=false)| 422        | RN-006           |
      | motor sem rascunho salvo em rule_drafts                    | 404        | DRAFT_NOT_FOUND  |
      | motor inexistente "motor-ausente"                          | 404        | ENGINE_NOT_FOUND |

  Cenário: CT-04 - Bloquear alteração de versão já publicada por imutabilidade (RN-006, CA-03)
    Dado que existe a versão publicada "1" para o motor "elegibilidade-credito"
    Quando um cliente tenta enviar requisição PUT, PATCH ou DELETE para "/api/v1/engines/elegibilidade-credito/versions/1"
    Então o Control Plane recusa a operação com status 405 Method Not Allowed preservando o snapshot "v1" intacto

  Cenário: CT-05 - Proteger publicação contra duplo clique via Idempotency-Key e conflito otimista de rascunho
    Dado que o analista enviou uma publicação com "Idempotency-Key = req-uuid-1" e "expectedDraftVersion = 1" obtendo 201 na versão "1"
    Quando a mesma requisição é reenviada com o mesmo "Idempotency-Key = req-uuid-1" e mesmo payload
    Então o Control Plane retorna status 200 com o mesmo snapshot "v1" sem incrementar novamente a sequência de versões
    Mas quando o mesmo "Idempotency-Key = req-uuid-1" é reutilizado com payload divergente
    Então retorna conflito (409) com código "IDEMPOTENCY_CONFLICT"
    E quando o "expectedDraftVersion" diverge da versão atual do rascunho
    Então retorna conflito (409) com código "OPTIMISTIC_LOCK_CONFLICT"

  Cenário: CT-06 - Garantir resiliência via Embedded Outbox quando o Kafka estiver temporariamente indisponível
    Dado que o broker Kafka está temporariamente indisponível no instante da publicação
    Quando o analista publica a versão "1" de "elegibilidade-credito"
    Então o snapshot "v1" é persistido no MongoDB com "publicationDispatch.status = PENDING" e "eventId" fixo
    Quando o broker Kafka volta a responder e o relay agendado executa
    Então o evento é enviado ao tópico "plataforma-decisao.rules.published.v1" reutilizando o mesmo "eventId"
    E o registro "publicationDispatch.status" é atualizado para "SENT"

  Cenário: CT-07 - Publicar versão e inspecionar histórico e snapshot read-only de forma acessível no Portal Angular
    Dado que o analista está na página "/engines/elegibilidade-credito/versions"
    Quando o analista aciona "Publicar", informa "releaseNotes" no diálogo modal acessível e confirma
    Então o Portal bloqueia duplo envio durante a requisição, exibe a nova versão com badge "Versão ativa" e status de envio
    E ao abrir uma versão na gaveta de visualização, exibe todas as regras em modo somente leitura com link para simular no Sandbox
```

### 3.2 Matriz de Rastreabilidade
| Regra (`RN`) | Critério (`CA`) | Caso BDD (`CT`) | Camada de Teste Automatizado |
| :--- | :--- | :--- | :--- |
| `RN-002` | `CA-01` | `CT-01`, `CT-03` | Unitário (`RulePublicationServiceTest`) + Integração (`RulePublicationControlPlaneIT`) |
| `RN-006` | `CA-01`, `CA-03`, `CA-04` | `CT-01`, `CT-02`, `CT-03`, `CT-04` | Unitário (`RuleSnapshotChecksumTest`, `RulePublicationServiceTest`) + WebMvc (`RulePublicationControllerTest`) + Integração (`RulePublicationControlPlaneIT`) |
| `RN-007` | `CA-02` | `CT-01` | Unitário (`KafkaRulePublishedEventPublisherAdapterTest`) + Integração (`RulePublicationControlPlaneIT` + `KafkaContainer`) |
| `—` | `CA-02`, `CA-04` | `CT-05`, `CT-06`, `CT-07` | Unitário (`RulePublicationOutboxRelayTest`) + Integração (`RulePublicationControlPlaneIT` + `Awaitility`) + Vitest + Playwright E2E |

### 3.3 Alvos de Qualidade e Mutação
- **Testes Unitários Backend (JUnit 6 + AssertJ + Mockito):** determinismo de `RuleSnapshotChecksum`, regras de `RulePublicationService`, idempotência e relay de outbox em `RulePublicationOutboxRelay`.
- **Mutação Backend (PITest `1.30.2`):** `>= 80%` (meta `>= 85%`) sobre `com.plataformadecisao.core.publication.*` e `com.plataformadecisao.controlplane.publication.{domain,application}.*`.
- **Integração Backend (Testcontainers `MongoDBContainer("mongo:8")` + `KafkaContainer("apache/kafka:4.2.2")` + `Awaitility`):** `RulePublicationControlPlaneIT.java` validando incremento atômico `$inc`/`$max`, coleção `idempotency_keys` (TTL 24h), envio real do envelope JSON no tópico `plataforma-decisao.rules.published.v1` com `engineKey` como key e transição `PENDING -> SENT`.
- **Testes Unitários & Mutação Frontend (Vitest + StrykerJS):** specs para `VersionsApiService`, `VersionsStore`, `PublishVersionDialogComponent` e `VersionsHistoryPageComponent` com StrykerJS `>= 75%` (meta `>= 80%`).
- **E2E (Playwright Chromium):** fluxo de publicação com modal, atualização do histórico de versões e abertura de snapshot *read-only*.

### 3.4 Validação do Gate DoR (Checklist Aprovada em 2026-11-20)
- [x] **Camada 1 (Negócio):** narrativa clara, critérios `CA-01`..`CA-04` objetivos e regras `RN-002`, `RN-006`, `RN-007` registradas em [regras-negocio.md](../../contexto/regras-negocio.md).
- [x] **Camada 2 (Técnica):** arquitetura alinhada às [ADR-0001](../../contexto/adrs/ADR-0001-arquitetura-multimodulo-control-execution-plane.md) e [ADR-0002](../../contexto/adrs/ADR-0002-modelo-regras-outbox-fanout-runtime.md), Embedded Outbox, endpoints REST, tópico Kafka `plataforma-decisao.rules.published.v1`, modelagem MongoDB, impacto Angular (`features/versions/`), RNFs e tarefas `T1`..`T6` completos.
- [x] **Camada 3 (BDD):** cenários `CT-01`..`CT-07` cobrindo feliz, regras, imutabilidade, idempotência, resiliência do outbox e UI com matriz de rastreabilidade.
- [x] **Fatiamento Vertical:** história pronta e movida para `historias/refinadas/` (DoR aprovado).

---

## Camada 4 — Registro de Entrega e Sincronização (`escrever-documentacao`)

- **Data de Conclusão:** `2026-11-21`
- **Artefatos Entregues:**
  - **Backend `decision-core` (`com.plataformadecisao.core.publication`):** `RuleSnapshotChecksum` (SHA-256 canônico determinístico com normalização decimal e ordenação de mapas) + `RuleSnapshotChecksumTest`.
  - **Backend `control-plane` (`com.plataformadecisao.controlplane.publication`):** `RuleSnapshot` (imutável), `PublicationDispatch`, `RuleVersionSummary`, `PublishedVersionsPage`, `PublishRuleCommand`, `PublishRuleResult`, `IdempotencyRecord`, `EmptyRuleSetPublicationException` (`RN-006`), `IdempotencyConflictException` (`IDEMPOTENCY_CONFLICT`), `RulePublicationService`, `RulePublicationOutboxRelay`, `PublicationSchedulingConfig`, `PublicationOutboxScheduler`, `PublicationBeanConfig` (com métricas Micrometer `plataforma_decisao_publications_total` e `plataforma_decisao_outbox_pending`), `RuleSnapshotDocument` (`rule_snapshots` + 3 índices), `IdempotencyKeyDocument` (`idempotency_keys` + TTL 24h), `MongoRuleSnapshotRepositoryAdapter` (append-only), `MongoPublishedSnapshotReaderAdapter` (`@Primary` no `PublishedSnapshotReaderPort`), `MongoIdempotencyStoreAdapter`, `MongoEngineVersionSequenceAdapter` (`$inc`/`$max` sem incrementar `@Version`), `RulePublishedEventEnvelope` + `KafkaRulePublishedEventPublisherAdapter` (`plataforma-decisao.rules.published.v1`, partition key `engineKey`, headers UTF-8, `acks=all`), `RulePublicationController` e extensão em `GlobalExceptionHandler` (`RN-006`, `IDEMPOTENCY_CONFLICT`, `405 METHOD_NOT_ALLOWED`).
  - **Frontend Angular 22.3.0 (`features/versions/`):** `version.model.ts`, `VersionsApiService` (`Idempotency-Key`), `VersionsStore` (Signals + `activeVersionNumber`), `PublishVersionDialogComponent` (focus trap, `Esc`, resumo ativas/desabilitadas), `VersionHistoryTableComponent`, `VersionSnapshotDrawerComponent` (*read-only*) e `VersionsHistoryPageComponent` em `/engines/:engineKey/versions` integrada em `engine-detail.page.html` e `decision-table-editor.page.html`.
- **Evidências de Qualidade & Gate DoD:**
  - **Backend (`.\mvnw.cmd verify`):** `163/163` testes passando (`47` `decision-core` + `105` `control-plane` unitários/`@WebMvcTest` + `11` Testcontainers ITs com `mongo:8` e `apache/kafka:4.2.2` reais incluindo `RulePublicationControlPlaneIT` e pausa do broker para `CT-06` + `Awaitility`).
  - **Mutação Backend (PITest `1.30.2`):** `decision-core` **`83%`** (`228/276`, Line Coverage `95%`); `control-plane` **`86%`** (`214/249`, Line Coverage `99%`).
  - **Pureza Hexagonal & Angular 22+:** `0` imports proibidos (`81` arquivos backend) e `0` padrões legados (`79` arquivos frontend); build de produção `npm.cmd run build` concluído (`5.442s`).
  - **Frontend Unitário & Mutação:** `75/75` testes Vitest (`30` arquivos) passando; StrykerJS focado em `features/versions/` atingiu **`89,72%`** (`0` sem cobertura; a reexecução global posterior sobre `1803` mutantes avançou até `61%` antes de ser interrompida pelo reinício do servidor).
  - **E2E & Validação Local (Fase 7):** `healthcheck-local.ps1` aprovado (`:27017`, `:9092`, `:8085`, `:8080`, `:4200`) e Playwright Chromium **`8/8` passando** nos modos mock (`16.4s`) e **live backend + MongoDB 8 + Kafka 4.2.2 (`19.3s`)**.
- **Governança & Sincronização:** `RN-002` e `RN-006` ativadas em [regras-negocio.md](../../contexto/regras-negocio.md), [contratos-rest-control-plane.md](../../docs/contratos-rest-control-plane.md), [README.md](../../README.md), [CHANGELOG.md](../../CHANGELOG.md), READMEs de backend/frontend, [EP-001](../../contexto/epicos/EP-001-portal-parametrizacao-regras.md) e [estado-sessao.md](../../contexto/estado-sessao.md) atualizados (`US-004` concluída).
