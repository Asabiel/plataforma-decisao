---
tipo: documentacao-capacidade
camada: docs-produto
projeto: plataforma-decisao
status: ativo
atualizado_em: 2026-12-30
epicos: [EP-001, EP-002, EP-006]
historias: [US-001, US-002, US-004, US-018]
regras_negocio: [RN-001, RN-002, RN-003, RN-004, RN-005, RN-006, RN-009, RN-011, RN-012, RN-019]
adrs: [ADR-0001, ADR-0002, ADR-0004, ADR-0005, ADR-0012]
tags: [funcionalidades, motores-nativos, tabela-decisao, versionamento, outbox, rollback]
---

# 1. Motores Nativos de Tabelas de Decisão (`NATIVE`)

---

## 1. Visão Geral e Escopo da Capacidade

A capacidade de **Motores Nativos (`NATIVE`)** entrega o ciclo de vida completo de regras de negócio estruturadas como **Tabelas de Decisão JSON**, desde o cadastro do contrato tipado até a publicação imutável, distribuição confiável via Kafka, comparação estrutural entre versões (*diff*) e *rollback* em 1 clique.

- **Personas atendidas:** Analista de Regras de Negócio (`PER-01`), Engenheiro de Plataforma / SRE (`PER-02`) e Aprovadores de Mudança (`PER-03`).
- **Separação de responsabilidades:**
  - **Portal Angular (`apps/frontend`):** experiência de gestão em `/engines`, editor tabular acessível em `/engines/:engineKey/rules` e histórico/diff/rollback em `/engines/:engineKey/versions`.
  - **`decision-core` (Java 25 puro):** concentra `EngineKey`, `EngineContract`, `RuleDefinition` (`sealed interface` permitindo `DecisionTableDefinition`), `RuleContractValidator`, `DecisionTableEvaluator`, `NumericValues` (`BigDecimal`) e `RuleSnapshotChecksum` (SHA-256 canônico).
  - **`control-plane` (`:8080`):** bounded contexts hexagonais `engine`, `ruleset` e `publication`, único dono das coleções `engines`, `rule_drafts`, `rule_snapshots` e `idempotency_keys` no MongoDB 8.
  - **`engine-runtime` (`:8081+`):** executa o mesmo avaliador `decision-core` em memória a partir de snapshots imutáveis recebidos via bootstrap HTTP ou Kafka.

---

## 2. Fluxo Arquitetural

```mermaid
flowchart LR
    UI["Portal Angular<br/>(/engines/*)"] -->|"REST + X-Tenant-Id"| CP["Control Plane<br/>(engine · ruleset · publication)"]
    CP -->|"Valida contrato, regras<br/>& SHA-256 canônico"| Core["decision-core<br/>(Java 25 Puro)"]
    CP -->|"engines · rule_drafts ·<br/>rule_snapshots · idempotency_keys"| DB[("MongoDB 8<br/>(plataforma_decisao_db)")]
    CP -->|"Embedded Outbox<br/>(claim lease 30s)"| K["Apache Kafka 4.2.2<br/>(rules.published.v1)"]
    K -->|"Fan-out por instância<br/>(CAS monotônico)"| ER["engine-runtime<br/>(Zero MongoDB)"]
    ER -.->|"Bootstrap inicial<br/>GET /versions/latest"| CP
```

---

## 3. Detalhamento das Funcionalidades

### 3.1 Cadastro de Motores e Contratos Tipados (`US-001`, `RN-001`, `RN-002`, `RN-011`)

Permite criar, listar (paginado e filtrável por busca), consultar e atualizar metadados e esquemas de entrada e saída de cada motor de decisão.

- **Identificador `EngineKey`:** formato estrito `kebab-case` (`^[a-z0-9]+(?:-[a-z0-9]+)*$`), tamanho entre `3` e `64` caracteres, **imutável** após a criação e único dentro do `tenantId` (`409 RN-001` em duplicidade).
- **Contrato (`EngineContract`):**
  - Exige de **`1` a `50` campos de entrada** (`inputFields`) e de **`1` a `50` campos de saída** (`outputFields`) antes de permitir publicação (`RN-002`).
  - Nomes de campo seguem `^[a-zA-Z][a-zA-Z0-9_]{0,63}$` sem duplicidade *case-insensitive* na mesma lista (`422 DUPLICATE_CONTRACT_FIELD`).
  - Tipos suportados (`FieldType`): **`STRING`**, **`NUMBER`** (precisão decimal exata via `BigDecimal` / `Decimal128`), **`BOOLEAN`** e **`LIST`**.
  - Flags por campo: `required` (indica obrigatoriedade no payload de entrada) e `pii` (marcação LGPD usada para mascaramento pré-emissão em [Auditoria LGPD](./06-auditoria-lgpd-trace-e-decision-analytics.md)).
- **Políticas configuráveis no topo do motor (`PUT /api/v1/engines/{engineKey}`):** `staticAnalysisPolicy`, `regressionGatePolicy`, `governancePolicy`, `auditPolicy` e `driftPolicy` — todas com padrões seguros e retrocompatíveis.
- **Controle otimista e proteção de rascunho (`RN-011`):**
  - Atualizações exigem o campo `version` (`@Version` no MongoDB); divergência retorna `409 OPTIMISTIC_LOCK_CONFLICT`.
  - Via `EngineContractCompatibilityPort` (`DraftEngineContractCompatibilityAdapter`), o sistema **bloqueia com `409 RN-011`** a remoção ou alteração de `FieldType` de qualquer campo referenciado pelo rascunho (`DRAFT`) ativo.
  - Versões já publicadas permanecem totalmente isoladas porque cada snapshot carrega seu próprio `contractSnapshot` imutável.

### 3.2 Editor de Tabelas de Decisão em Rascunho (`US-002`, `RN-003`..`RN-005`, `RN-009`, `RN-012`)

Oferece edição estruturada da política em estado `DRAFT` (`/engines/:engineKey/rules`) sem afetar as versões produtivas em execução.

- **Modelo polimórfico e limites:** `RuleDefinition` é uma `sealed interface` em Java 25 (`permits DecisionTableDefinition`), suportando até **`500` regras** por tabela e **`20` condições** por linha (`422 INVALID_RULE_DEFINITION`). IDs de regra duplicados ou prioridades negativas são rejeitados.
- **Matriz estrita `FieldType × ConditionOperator` (`RN-012`):**

| `FieldType` | Operadores Permitidos | Observações de Validação e Avaliação |
| :--- | :--- | :--- |
| `STRING` | `EQUALS`, `NOT_EQUALS`, `CONTAINS`, `IN` | Lista `IN` com `1..100` itens não vazia |
| `NUMBER` | `EQUALS`, `NOT_EQUALS`, `GREATER_THAN`, `GREATER_OR_EQUAL`, `LESS_THAN`, `LESS_OR_EQUAL`, `IN` | Comparação exata `BigDecimal.compareTo(...) == 0` (`500.0 == 500.000`); persistido como `Decimal128` |
| `BOOLEAN` | `EQUALS`, `NOT_EQUALS` | Rejeita strings ou números no lugar de booleano |
| `LIST` | `CONTAINS`, `EQUALS`, `NOT_EQUALS` | Verifica pertinência ou igualdade de lista |

- **Semântica determinística de avaliação (`RN-004`, `RN-005`, `RN-009`):**
  - Combinação **`AND`** entre todas as condições de uma mesma linha.
  - Campo opcional (`required = false`) ausente ou `null` avalia **toda** condição sobre ele para `false` (inclusive `NOT_EQUALS`).
  - Linhas desabilitadas (`enabled = false`) são preservadas no rascunho para edição futura, mas ignoradas na avaliação com rastro `SKIPPED_DISABLED`.
  - ***Hit Policies*:** `FIRST` (primeira linha satisfeita na ordem da tabela) ou `PRIORITY` (maior prioridade numérica; empate resolvido deterministicamente pela menor posição `order` crescente).
  - **Saídas e *Fallback*:** cada linha precisa declarar ao menos `1` campo de saída válido do contrato (saídas parciais permitidas). É permitida no máximo **`1` linha *fallback*** (`conditions` vazia), aplicada apenas quando nenhuma linha condicional casa.
  - **Sem *match* (`RN-009`):** sem linha satisfeita nem *fallback*, a avaliação responde `200 OK` com `matched = false`, `appliedRuleId = null` e `output = defaultOutput` (nunca HTTP `500`).
- **Experiência no Portal Angular:** filtro dinâmico de operadores pelo `FieldType`, reordenação acessível de regras via teclado, estado vazio orientado (`404 DRAFT_NOT_FOUND`), controle otimista (`version: null` na criação, `version >= 0` na atualização) e preservação integral dos dados editados em erros `422`/`409`.

### 3.3 Publicação Imutável e Embedded Outbox (`US-004`, `RN-006`)

Transforma o rascunho ativo em um snapshot imutável, sequencial, auditável e distribuído de forma confiável para todas as réplicas `engine-runtime`.

- **Pré-condições e gates:** exige contrato válido (`RN-002`), ao menos `1` regra válida e habilitada (`422 RN-006`), `expectedDraftVersion` igual à `@Version` atual do rascunho (`409 OPTIMISTIC_LOCK_CONFLICT`) e aprovação nos gates configurados do motor (análise estática `RN-020`, regressão `RN-021`, 4-olhos `RN-022` e ausência de experimento ativo `409 ACTIVE_EXPERIMENT_CONFLICT`).
- **Numeração sequencial sem transação multi-documento:** utiliza `findAndModify` atômico na coleção `engines` (`$inc` em `publishedVersionSequence` e `$max` em `latestPublishedVersion`), garantindo compatibilidade tanto com MongoDB standalone quanto com Replica Set.
- **Integridade criptográfica (`RuleSnapshotChecksum`):** calcula SHA-256 canônico normalizando escalas numéricas e ordenação de mapas, permitindo verificação ponta a ponta no runtime e nos diffs.
- **Idempotência de API (`Idempotency-Key`):** armazenada em `idempotency_keys` com índice **TTL `24h`**. Um *replay* idêntico retorna `200 OK` com o snapshot original; reutilizar a mesma chave com `expectedDraftVersion` ou `releaseNotes` divergentes retorna `409 IDEMPOTENCY_CONFLICT`.
- **Imutabilidade garantida (`RN-006`):** snapshots são *append-only* em `rule_snapshots`. Qualquer requisição `PUT`, `PATCH` ou `DELETE` para `/api/v1/engines/{engineKey}/versions/{versionNumber}` responde `405 Method Not Allowed`.
- **Embedded Outbox com *claim lease* distribuído (`ADR-0004`):** cada documento em `rule_snapshots` armazena `publicationDispatch` (`PENDING` → `SENT` / `FAILED`), `eventId` UUID fixo, `claimUntil` e `claimOwner` (índice `idx_rule_snapshots_outbox_pending_claim`). Múltiplas réplicas do `control-plane` disputam o envio via `findAndModify` com *lease* de `30s`, garantindo publicação *at-least-once* com `acks=all` e `enable.idempotence=true` em `plataforma-decisao.rules.published.v1`.

### 3.4 Diff Estrutural e Rollback Imutável em 1 Clique (`US-018`, `RN-019`)

Permite auditar mudanças antes e depois da publicação e restaurar rapidamente uma versão histórica sem violar a imutabilidade nem a monotonicidade de versões.

- **Diff Estrutural (`GET .../versions/diff?from={ref}&to={ref}`):** aceita números de versão publicados ou `DRAFT` em qualquer lado da comparação, retornando de forma determinística adições, remoções e alterações de contrato, `hitPolicy`, `defaultOutput` e linhas da tabela de decisão.
- **Rollback Imutável (`POST .../versions/{versionNumber}/rollback`):**
  - Nunca altera, apaga nem reativa a versão antiga diretamente.
  - Cria uma **nova versão sequencial `vN+1`** com o conteúdo exato da versão alvo (`vK`), preservando o mesmo `checksumSha256` e gravando o metadado imutável `rollbackOfVersion = vK`.
  - Dispara o fluxo normal de Outbox → Kafka garantindo convergência por CAS monotônico em todos os pods `engine-runtime`.
  - Exige `{ reason, expectedLatestVersion }`; bloqueia tentativa de rollback para a versão já ativa (`422 ROLLBACK_SAME_VERSION`).
  - Quando `governancePolicy.fourEyesRequired = true`, abre uma `ChangeRequest` (`202 Accepted`) em vez de publicar imediatamente. Bloqueado por `409 ACTIVE_EXPERIMENT_CONFLICT` se houver experimento ativo.

---

## 4. Referência Técnica Consolidada

### 4.1 Rotas do Portal Angular (`:4200`)

| Rota | Finalidade |
| :--- | :--- |
| `/engines` | Listagem paginada, busca e criação de motores nativos |
| `/engines/new` · `/engines/:engineKey/edit` | Formulário de metadados, contrato tipado e políticas do motor |
| `/engines/:engineKey` | Detalhe do motor, contrato, instâncias e atalhos para regras/sandbox/versões/qualidade |
| `/engines/:engineKey/rules` | Editor tabular de rascunho (`DRAFT`) |
| `/engines/:engineKey/versions` | Publicação, histórico, gaveta *read-only*, diff estrutural e rollback em 1 clique |

### 4.2 Endpoints REST Principais (`control-plane :8080`)

| Método | Rota | Descrição |
| :--- | :--- | :--- |
| `POST` / `GET` | `/api/v1/engines` | Cadastra ou lista motores nativos paginados (`search`, `sort`) |
| `GET` / `PUT` | `/api/v1/engines/{engineKey}` | Consulta ou atualiza motor/contrato (`@Version`, `RN-011`) |
| `GET` / `PUT` | `/api/v1/engines/{engineKey}/draft` | Lê ou salva o rascunho `DRAFT` da tabela de decisão |
| `POST` | `/api/v1/engines/{engineKey}/publish` | Publica snapshot imutável (`Idempotency-Key`, `X-Actor-Id`) |
| `GET` | `/api/v1/engines/{engineKey}/versions` | Histórico paginado decrescente de versões |
| `GET` | `/api/v1/engines/{engineKey}/versions/latest` · `/{v}` | Snapshot completo *read-only* (`PUT`/`PATCH`/`DELETE` → `405`) |
| `GET` | `/api/v1/engines/{engineKey}/versions/diff?from=&to=` | Diff estrutural entre versões ou `DRAFT` |
| `POST` | `/api/v1/engines/{engineKey}/versions/{v}/rollback` | Rollback imutável criando `vN+1` (`201`/`200`/`202`) |

### 4.3 Persistência MongoDB 8 e Mensageria Kafka

- **Coleções (`plataforma_decisao_db`, prefixadas por `tenantId`):** `engines`, `rule_drafts` (`Decimal128`, `@Version`), `rule_snapshots` (*append-only* + *Embedded Outbox* `claimUntil`/`claimOwner`) e `idempotency_keys` (TTL `24h`).
- **Tópico Kafka:** `plataforma-decisao.rules.published.v1` (partition key: `engineKey`; DLT no runtime: `plataforma-decisao.rules.published.v1-dlt`).

### 4.4 Principais Erros (`ProblemDetail` — RFC 9457)

| Status | `code` | Gatilho |
| :--- | :--- | :--- |
| `404` | `ENGINE_NOT_FOUND` / `DRAFT_NOT_FOUND` / `SNAPSHOT_NOT_FOUND` | Recurso inexistente no tenant atual |
| `405` | `METHOD_NOT_ALLOWED` | Tentativa de mutar versão publicada (`RN-006`) |
| `409` | `RN-001` / `RN-011` / `OPTIMISTIC_LOCK_CONFLICT` / `IDEMPOTENCY_CONFLICT` / `ACTIVE_EXPERIMENT_CONFLICT` | Chave duplicada, quebra de contrato com rascunho ativo, concorrência ou experimento aberto |
| `422` | `RN-001` / `RN-002` / `RN-003` / `RN-006` / `INVALID_OPERATOR_FOR_TYPE` / `INVALID_RULE_DEFINITION` / `ROLLBACK_SAME_VERSION` | Violação de formato, contrato, operador, tabela ou rollback inválido |

---

## 5. Rastreabilidade e Navegação

- **Contratos completos:** [contratos-rest-control-plane.md](../contratos-rest-control-plane.md) e [contratos-rest-engine-runtime.md](../contratos-rest-engine-runtime.md)
- **ADRs:** [ADR-0001](../../contexto/adrs/ADR-0001-arquitetura-multimodulo-control-execution-plane.md), [ADR-0002](../../contexto/adrs/ADR-0002-modelo-regras-outbox-fanout-runtime.md), [ADR-0004](../../contexto/adrs/ADR-0004-prontidao-kubernetes-multi-no.md), [ADR-0012](../../contexto/adrs/ADR-0012-multi-tenancy-logico-promocao-assinada-e-gitops.md)
- **Histórias:** [US-001](../../historias/concluidas/US-001-cadastrar-motor-decisao.md), [US-002](../../historias/concluidas/US-002-editar-tabela-decisao-rascunho.md), [US-004](../../historias/concluidas/US-004-publicar-versao-regras-e-distribuir.md), [US-018](../../historias/concluidas/US-018-rollback-um-clique-e-diff-visual-versoes.md)
- **Regras:** [regras-negocio.md](../../contexto/regras-negocio.md) (`RN-001`..`RN-006`, `RN-009`, `RN-011`, `RN-012`, `RN-019`)
- **Exemplos práticos:** [exemplos/README.md](../../exemplos/README.md) (`elegibilidade-credito-pf`, `precificacao-desconto-comercial`, `analise-fraude-transacao`)
- **Navegação:** [README principal](../../README.md) · [Próxima: 2. Motores Padrão OMG DMN (Apache KIE) →](./02-motores-padrao-omg-dmn-apache-kie.md)
