---
id: US-002
epico: EP-001
titulo: "Criar e editar tabela de decisão em rascunho com condições JSON e Hit Policy"
status: backlog
prioridade: alta
regras_negocio: [RN-003, RN-004, RN-005, RN-011, RN-012]
adrs: [ADR-0001, ADR-0002]
atualizado_em: 2026-11-20
tags: [historia, control-plane, tabela-decisao, dmn]
---

# US-002 — Criar e editar tabela de decisão em rascunho com condições JSON e Hit Policy

> **História Evolutiva em 4 Camadas:** Consulte [quality-gates.md](../../../../vault/04-qualidade/quality-gates.md) para validar DoR e DoD.

---

## Camada 1 — Visão de Negócio (`criar-historia-negocio`)

### 1.1 Contexto e Valor de Negócio
Com o motor cadastrado, o Analista de Regras precisa de uma interface e estrutura clara para escrever a lógica de decisão sem programar. O formato inicial escolhido é a **Tabela de Decisão** (estilo DMN simplificado com condições estruturadas em JSON), permitindo evoluir regras em modo **rascunho (`DRAFT`)** sem afetar o ambiente em execução.

### 1.2 Narrativa da História
- **Como** Analista de Regras de Negócio (`PER-01`)
- **Quero** criar e editar um rascunho de Tabela de Decisão vinculado a um motor, definindo linhas com condições, prioridades, saídas e *Hit Policy*
- **Para que** eu possa modelar decisões complexas de forma visual, ordenada e segura antes de testá-las e publicá-las.

### 1.3 Regras de Negócio Vinculadas
*(Registradas em [regras-negocio.md](../../contexto/regras-negocio.md))*
- `RN-003`: Toda versão em edição (`DRAFT`) pertence a um único motor e deve referenciar apenas campos declarados no contrato daquele motor.
- `RN-004`: Todas as condições dentro de uma mesma linha são combinadas com `AND`, campo opcional ausente -> `false`, linha fallback única e ao menos 1 saída válida por linha.
- `RN-005`: Múltiplas linhas satisfeitas são resolvidas conforme a *Hit Policy* (`FIRST` ou `PRIORITY` com desempate por menor `order`), ignorando linhas desabilitadas.
- `RN-011`: Alterações incompatíveis no contrato do motor (remoção ou mudança de tipo de campo usado no `DRAFT`) são bloqueadas com conflito (`409` / `RN-011`).
- `RN-012`: Operadores e valores das condições devem ser estritamente compatíveis com o `FieldType` do campo.

### 1.4 Critérios de Aceite de Negócio
- `CA-01`: O analista consegue selecionar um motor cadastrado e criar/editar seu rascunho (`DRAFT`) escolhendo a `hitPolicy` (`FIRST` ou `PRIORITY`) e uma saída padrão caso nenhuma regra case.
- `CA-02`: Cada linha da tabela permite adicionar/remover condições sobre campos de entrada do contrato usando operadores (`EQUALS`, `NOT_EQUALS`, `GREATER_THAN`, `GREATER_OR_EQUAL`, `LESS_THAN`, `LESS_OR_EQUAL`, `IN`, `CONTAINS`), definir prioridade numérica, descrição e os valores de saída esperados.
- `CA-03`: O sistema impede salvar condições ou saídas que referenciem campos inexistentes no contrato do motor (`RN-003`).
- `CA-04`: O analista consegue reordenar linhas da tabela (essencial quando `hitPolicy = FIRST`) e persistir o rascunho no Portal.

### 1.5 Escopo, Fora de Escopo e Dependências
- **Inclui:** CRUD de rascunho (`DRAFT`) de Tabela de Decisão no Control Plane (API + Editor Visual Angular).
- **Não inclui (fora de escopo desta fatia):** Execução/simulação das regras (`US-003`), publicação (`US-004`) e outros formatos como CEL ou Python.
- **Dependências:** `US-001` (motor e contrato cadastrados).

---

## Camada 2 — Refinamento Técnico / Engenharia de Software (`refinar-historia-tecnica`)

### 2.1 Análise de Impacto Arquitetural
- **Decisões Arquiteturais / ADRs:** [ADR-0001](../../contexto/adrs/ADR-0001-arquitetura-multimodulo-control-execution-plane.md) (núcleo puro em `decision-core` + `control-plane` hexagonal) e [ADR-0002](../../contexto/adrs/ADR-0002-modelo-regras-outbox-fanout-runtime.md) (`sealed interface RuleDefinition`, matriz `FieldType x ConditionOperator` e normalização `BigDecimal`).
- **Módulo `decision-core` (Java 25 puro — zero dependências Spring/Mongo/Jackson):**
  - Pacote `com.plataformadecisao.core.rule`:
    - `RuleDefinition` (`sealed interface permits DecisionTableDefinition`): abstração extensível para comportar futuros formatos (CEL, Python sandboxed).
    - `HitPolicy` (`enum`): `FIRST`, `PRIORITY`.
    - `ConditionOperator` (`enum`): `EQUALS`, `NOT_EQUALS`, `GREATER_THAN`, `GREATER_OR_EQUAL`, `LESS_THAN`, `LESS_OR_EQUAL`, `IN`, `CONTAINS`.
    - `RuleCondition` (`record`): `field`, `operator`, `value` (`Object` validado e normalizado conforme `FieldType`).
    - `DecisionRule` (`record`): `id` (`String` UUID/slug único na tabela), `order` (`int >= 0`), `priority` (`int >= 0`), `description` (`String` nullable `<= 255`), `enabled` (`boolean`), `conditions` (`List<RuleCondition>`), `outputs` (`Map<String, Object>`).
    - `DecisionTableDefinition` (`record implements RuleDefinition`): `hitPolicy`, `rules`, `defaultOutput` (`Map<String, Object>`).
    - `RuleContractValidator`: serviço de domínio puro que valida:
      - `RN-003`: todo `condition.field` existe em `EngineContract.inputFields()`, e toda chave em `rule.outputs` e `defaultOutput` existe em `EngineContract.outputFields()`.
      - Matriz estrita **`FieldType x ConditionOperator`**:
        - `STRING`: `EQUALS`, `NOT_EQUALS`, `CONTAINS`, `IN` (`value`: `String`, ou `List<String>` não vazia para `IN`).
        - `NUMBER`: `EQUALS`, `NOT_EQUALS`, `GREATER_THAN`, `GREATER_OR_EQUAL`, `LESS_THAN`, `LESS_OR_EQUAL`, `IN` (`value`: numérico finito convertido para `BigDecimal`, ou `List<BigDecimal>` não vazia para `IN`).
        - `BOOLEAN`: `EQUALS`, `NOT_EQUALS` (`value`: `Boolean`).
        - `LIST`: `CONTAINS`, `EQUALS`, `NOT_EQUALS` (`CONTAINS` exige escalar `String`/`Number`/`Boolean`; `EQUALS`/`NOT_EQUALS` exige `List` homogênea de escalares).
      - Invariantes estruturais: máximo `500` regras por tabela, máximo `20` condições por regra, máximo `100` itens em operador `IN`, `priority >= 0`, `>= 1` campo em `rule.outputs`, unicidade de `rule.id` e no máximo **1 linha fallback** (`conditions` vazio) por tabela.
    - Exceção pura: `InvalidRuleDefinitionException` (códigos `RN-003`, `INVALID_OPERATOR_FOR_TYPE`, `INVALID_CONDITION_VALUE`, `INVALID_OUTPUT_VALUE`, `INVALID_RULE_DEFINITION`).
- **Módulo `control-plane` (Spring Boot 4.2.0 `:8080`, novo bounded context `com.plataformadecisao.controlplane.ruleset`):**
  - `domain/model`: `RuleDraft` (`id`, `engineKey`, `ruleDefinition`, `basedOnVersion` nullable, `version`, `createdAt`, `updatedAt`, `updatedBy`).
  - `domain/exception`: `RuleDraftNotFoundException` (`DRAFT_NOT_FOUND`), `RuleDraftConcurrencyException` (`OPTIMISTIC_LOCK_CONFLICT`).
  - `domain/port/in`: `GetRuleDraftUseCase`, `SaveRuleDraftUseCase`.
  - `domain/port/out`: `RuleDraftRepositoryPort`, `EngineLookupPort` (consulta `EngineRepositoryPort` do contexto `engine` para obter o `EngineContract` atual).
  - **Integração com `US-001` (`RN-011`):** implementar `DraftEngineContractCompatibilityAdapter` (`@Component`) para a porta `EngineContractCompatibilityPort` introduzida na `US-001`, substituindo o adaptador padrão *no-op* e lançando `IncompatibleContractChangeException` (`409` / `RN-011`) caso uma edição de contrato remova ou altere o tipo de qualquer campo referenciado no `DRAFT` ativo.
  - `application/service`: `RuleDraftManagementService`.
  - `adapter/in/web`: `RuleDraftController`, DTOs `record`, `RuleDraftWebMapper` e extensão do `GlobalExceptionHandler` para `RuleDraftNotFoundException`, `RuleDraftConcurrencyException` e `InvalidRuleDefinitionException`.
  - `adapter/out/persistence`: `RuleDraftDocument`, `SpringDataRuleDraftRepository`, `RuleDraftPersistenceMapper`, `MongoRuleDraftRepositoryAdapter`.
- **Módulo Frontend (`Produtos/plataforma-decisao/apps/frontend/src/app/features/rules/`):**
  - Feature dedicada `rules/` integrada à navegação do detalhe do motor (`/engines/:engineKey`).

---

### 2.2 Contratos REST (OpenAPI)
**Headers padrão:** `Content-Type: application/json`, `X-Correlation-Id` (propagado/gerado) e `X-Actor-Id` (opcional para registrar `updatedBy` enquanto não houver autenticação dedicada).

| Método e Rota | Request DTO | Response (`2xx`) | Erros (`ProblemDetail`) | Idempotência |
| :--- | :--- | :--- | :--- | :--- |
| `GET /api/v1/engines/{engineKey}/draft` | `—` | `200 OK` (`RuleDraftResponse`) | `400`, `404`, `422` | Sim (leitura sem efeito colateral) |
| `PUT /api/v1/engines/{engineKey}/draft` | `SaveRuleDraftRequest` | `200 OK` (`RuleDraftResponse`) | `400`, `404`, `409`, `422` | Condicional (via `version`) |

> **Semântica do `GET` sem rascunho:** caso o motor exista mas ainda não possua rascunho salvo, retorna `404 DRAFT_NOT_FOUND` (sem criar documento em `GET`), e o Portal exibe o estado vazio com o botão `"Criar tabela de decisão"`.

#### Exemplo `PUT /api/v1/engines/elegibilidade-credito/draft` (`SaveRuleDraftRequest`)
- Na primeira gravação de rascunho do motor, `version` deve ser `null`; nas atualizações subsequentes, exige `version >= 0` para controle otimista.
- A ordem de avaliação para `hitPolicy = FIRST` e desempate é definida pela posição (`0..N-1`) no array `rules`.
```json
{
  "ruleType": "DECISION_TABLE",
  "hitPolicy": "PRIORITY",
  "rules": [
    {
      "id": "regra-vip-score-alto",
      "priority": 100,
      "description": "Aprovação automática para score alto e renda compatível",
      "enabled": true,
      "conditions": [
        { "field": "idade", "operator": "GREATER_OR_EQUAL", "value": 21 },
        { "field": "scoreCredito", "operator": "GREATER_OR_EQUAL", "value": 750 },
        { "field": "rendaMensal", "operator": "GREATER_THAN", "value": 3000.00 }
      ],
      "outputs": {
        "aprovado": true,
        "limiteSugerido": 15000.00,
        "motivo": "APROVADO_SCORE_ALTO"
      }
    },
    {
      "id": "regra-fallback",
      "priority": 0,
      "description": "Regra padrão quando nenhuma condição anterior for satisfeita",
      "enabled": true,
      "conditions": [],
      "outputs": {
        "aprovado": false,
        "limiteSugerido": 0,
        "motivo": "NAO_ELEGIVEL"
      }
    }
  ],
  "defaultOutput": {
    "aprovado": false,
    "limiteSugerido": 0,
    "motivo": "SEM_REGRA_APLICAVEL"
  },
  "version": 0
}
```

#### Exemplo Response `200 OK` (`RuleDraftResponse`)
```json
{
  "id": "01934b12-1040-7000-9c22-4a8e01b2c3d4",
  "engineKey": "elegibilidade-credito",
  "ruleType": "DECISION_TABLE",
  "hitPolicy": "PRIORITY",
  "rules": [
    {
      "id": "regra-vip-score-alto",
      "order": 0,
      "priority": 100,
      "description": "Aprovação automática para score alto e renda compatível",
      "enabled": true,
      "conditions": [
        { "field": "idade", "operator": "GREATER_OR_EQUAL", "value": 21 },
        { "field": "scoreCredito", "operator": "GREATER_OR_EQUAL", "value": 750 },
        { "field": "rendaMensal", "operator": "GREATER_THAN", "value": 3000.00 }
      ],
      "outputs": {
        "aprovado": true,
        "limiteSugerido": 15000.00,
        "motivo": "APROVADO_SCORE_ALTO"
      }
    },
    {
      "id": "regra-fallback",
      "order": 1,
      "priority": 0,
      "description": "Regra padrão quando nenhuma condição anterior for satisfeita",
      "enabled": true,
      "conditions": [],
      "outputs": {
        "aprovado": false,
        "limiteSugerido": 0,
        "motivo": "NAO_ELEGIVEL"
      }
    }
  ],
  "defaultOutput": {
    "aprovado": false,
    "limiteSugerido": 0,
    "motivo": "SEM_REGRA_APLICAVEL"
  },
  "basedOnVersion": null,
  "version": 1,
  "updatedBy": "analista.credito",
  "createdAt": "2026-11-20T18:30:00Z",
  "updatedAt": "2026-11-20T18:45:00Z"
}
```

#### Mapeamento de Erros (`ProblemDetail` — RFC 9457)
| Status | `code` | Cenário |
| :--- | :--- | :--- |
| `400 Bad Request` | `VALIDATION_ERROR` | JSON malformado, `hitPolicy` ou `operator` desconhecido, campos obrigatórios nulos |
| `404 Not Found` | `ENGINE_NOT_FOUND` | `engineKey` não cadastrado |
| `404 Not Found` | `DRAFT_NOT_FOUND` | Motor existe, porém ainda não possui rascunho salvo (apenas em `GET`) |
| `409 Conflict` | `OPTIMISTIC_LOCK_CONFLICT` | `version` no `PUT` ausente quando já existe rascunho ou divergente da versão persistida |
| `422 Unprocessable Entity` | `RN-001` | `engineKey` na rota fora do padrão `kebab-case` |
| `422 Unprocessable Entity` | `RN-003` | Condição ou saída referencia campo inexistente no contrato atual do motor |
| `422 Unprocessable Entity` | `INVALID_OPERATOR_FOR_TYPE` | Operador incompatível com o `FieldType` do campo (ex.: `GREATER_THAN` em `BOOLEAN`) |
| `422 Unprocessable Entity` | `INVALID_CONDITION_VALUE` | Tipo do valor na condição diverge do `FieldType` ou lista vazia em `IN` |
| `422 Unprocessable Entity` | `INVALID_OUTPUT_VALUE` | Valor de saída incompatível com `FieldType` ou linha sem nenhum campo de saída |
| `422 Unprocessable Entity` | `INVALID_RULE_DEFINITION` | Mais de 1 fallback, `rule.id` duplicado, `priority < 0` ou excesso de linhas/condições |

---

### 2.3 Mensageria Kafka (KRaft)
- **Tópicos produzidos:** N/A na `US-002` *(edições em rascunho permanecem isoladas no Control Plane até a publicação na `US-004`)*.
- **Tópicos consumidos:** N/A na `US-002`.
- **Partition Key / Retry / DLT / Idempotência:** N/A na `US-002`.

---

### 2.4 Modelagem MongoDB
- **Banco / Coleção:** `plataforma_decisao_db` / `rule_drafts` (`RuleDraftDocument`)
- **Estrutura do Documento:**
  - `_id`: `String` (UUID gerado na criação do agregado `RuleDraft`)
  - `engineKey`: `String` (referência lógica ao motor em `engines`)
  - `ruleType`: `String` (`"DECISION_TABLE"`)
  - `hitPolicy`: `String` (`"FIRST"` | `"PRIORITY"`)
  - `rules`: `List<DecisionRuleSubdocument>` (ordem preservada: `{ id, order, priority, description, enabled, conditions: [{ field, operator, value }], outputs: Map<String, Object> }`)
  - `defaultOutput`: `Map<String, Object>` (nullable/vazio)
  - `basedOnVersion`: `Integer` (nullable — atualizado na publicação `US-004` para rastrear a origem do rascunho)
  - `version`: `Long` (`@Version` para controle otimista)
  - `updatedBy`: `String` (nullable)
  - `createdAt`: `Instant` UTC (`@CreatedDate`)
  - `updatedAt`: `Instant` UTC (`@LastModifiedDate`)
  - **Precisão numérica:** valores `BigDecimal` armazenados com conversor explícito `Decimal128` / `BigDecimal` no Spring Data MongoDB (ou normalizados em `RuleDraftPersistenceMapper` sem perda de precisão `Double`).
- **Índices Obrigatórios:**
  - `{ engineKey: 1 }` (`unique: true`, nome `idx_rule_drafts_engine_key_unique`) — garante no máximo 1 rascunho ativo por motor.
  - `{ updatedAt: -1 }` (nome `idx_rule_drafts_updated_at_desc`).
- **Migração / Retrocompatibilidade:** Coleção nova; motores criados na `US-001` iniciam sem documento em `rule_drafts`.

---

### 2.5 Impacto Frontend Angular 22+
- **Rotas (lazy-loaded):**
  - `/engines/:engineKey/rules` (`DecisionTableEditorPageComponent`) — acessível via aba/botão na tela de detalhe do motor (`/engines/:engineKey`).
- **Componentes Smart (`pages/`) & Presentational (`ui/`):**
  - **Page:** `DecisionTableEditorPageComponent` (carrega contrato do motor + rascunho atual, gerencia `CanDeactivate` quando há alterações não salvas).
  - **UI (`features/rules/ui/`):**
    - `HitPolicySelectorComponent` (`FIRST` vs `PRIORITY` com explicação de comportamento).
    - `DecisionTableGridComponent` (tabela editável de regras com toggle `enabled`, prioridade numérica, descrição e coluna de ações).
    - `ConditionCellEditorComponent` (seleciona campo de `inputFields`, filtra `ConditionOperator` válidos pelo `FieldType` do campo e adapta o input para texto, número, booleano ou chips para `IN`).
    - `OutputFieldsFormComponent` (gera campos tipados de saída para cada linha e para `defaultOutput` a partir de `outputFields`).
    - `RuleRowReorderControlsComponent` (botões Subir/Descer acessíveis via teclado + reordenação).
- **Store / Service (`data/`) & Signals:**
  - `RulesDraftApiService` usando `inject(HttpClient)`.
  - `RuleDraftStore` gerenciando `draft`, `engineContract`, `loading`, `saving`, `dirty`, `error` (`ProblemDetail | null`), e `computed()` para `ruleCount`, `fallbackCount` (alerta se `> 1`) e `canSave`.
- **UX, Erros & Acessibilidade:**
  - Estados explícitos `loading` (`aria-busy="true"`), `empty` (`"Nenhum rascunho criado"` com botão `"Criar tabela de decisão"`), e `error` (`ProblemDetailAlertComponent` com `role="alert"` preservando os dados editados).
  - Reordenação 100% operável por teclado (`aria-label="Mover regra N para cima/baixo"`), labels associados (`for`/`id`), destaque visual para linhas desabilitadas ou marcadas como fallback (`0` condições).

---

### 2.6 Requisitos Não Funcionais (Segurança, Performance, Observabilidade)
- **Segurança & Validação:** validação estrutural na borda (`@Valid`) e validação semântica completa no `decision-core` (`RuleContractValidator`). Limites explícitos: `<= 500` regras, `<= 20` condições/regra, `<= 100` itens em operador `IN`, `description <= 255`.
- **Performance & Limites:** documento único por motor carregado por índice único `idx_rule_drafts_engine_key_unique`; tamanho do documento `< 512 KB` para caber com folga em eventos Kafka futuros (`US-004`).
- **Observabilidade (Logs/Métricas/Tracing):** propagação de `correlationId` no MDC, logs SLF4J registrando `engineKey`, `hitPolicy`, quantidade de regras e `version` sem registrar literais sensíveis de condições/saídas (LGPD).

---

### 2.7 Decomposição em Tarefas Técnicas
- [ ] **T1 — Domínio Puro de Regras (`decision-core`) & Aplicação (`control-plane`):** implementar `RuleDefinition`, `DecisionTableDefinition`, `DecisionRule`, `RuleCondition`, `HitPolicy`, `ConditionOperator`, `RuleContractValidator`, `InvalidRuleDefinitionException` no `decision-core`, e `RuleDraft`, portas e `RuleDraftManagementService` no `control-plane`.
- [ ] **T2 — Persistência MongoDB (`control-plane`):** criar `RuleDraftDocument`, `SpringDataRuleDraftRepository`, índices (`idx_rule_drafts_engine_key_unique`, `idx_rule_drafts_updated_at_desc`), conversor `BigDecimal`/`Decimal128`, `RuleDraftPersistenceMapper` e `MongoRuleDraftRepositoryAdapter`.
- [ ] **T3 — Camada Web REST (`control-plane`):** implementar `RuleDraftController` (`GET`/`PUT /api/v1/engines/{engineKey}/draft`), DTOs `record`, `RuleDraftWebMapper`, extensão do `GlobalExceptionHandler` (`ProblemDetail`) e OpenAPI.
- [ ] **T4 — Frontend Angular 22+ (`features/rules/`):** implementar `RulesDraftApiService`, `RuleDraftStore`, `DecisionTableEditorPageComponent`, editores dinâmicos de condição/saída, reordenação acessível por teclado e guarda de saída sem salvar.
- [ ] **T5 — Qualidade Completa:** cenários BDD na Camada 3 (DoR), unitários JUnit 6 + AssertJ + Mockito + PITest (`>= 80%`), integração Testcontainers `MongoDBContainer` (`*IT.java`), Vitest + StrykerJS (`>= 75%`) e Playwright E2E.
- [ ] **T6 — Documentação & Sync do Cofre:** atualizar OpenAPI, READMEs, `CHANGELOG.md` e Camada 4 da `US-002`.

---

## Camada 3 — Qualidade e Casos de Teste BDD (`garantir-qualidade`)
*(Pendente)*

---

## Camada 4 — Registro de Entrega e Sincronização (`escrever-documentacao`)
*(Pendente)*
