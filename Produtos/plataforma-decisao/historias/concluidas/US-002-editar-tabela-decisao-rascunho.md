---
id: US-002
epico: EP-001
titulo: "Criar e editar tabela de decisão em rascunho com condições JSON e Hit Policy"
status: concluida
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
- [x] **T1 — Domínio Puro de Regras (`decision-core`) & Aplicação (`control-plane`):** implementar `RuleDefinition`, `DecisionTableDefinition`, `DecisionRule`, `RuleCondition`, `HitPolicy`, `ConditionOperator`, `RuleContractValidator`, `InvalidRuleDefinitionException` no `decision-core`, e `RuleDraft`, portas e `RuleDraftManagementService` no `control-plane`.
- [x] **T2 — Persistência MongoDB (`control-plane`):** criar `RuleDraftDocument`, `SpringDataRuleDraftRepository`, índices (`idx_rule_drafts_engine_key_unique`, `idx_rule_drafts_updated_at_desc`), conversor `BigDecimal`/`Decimal128`, `RuleDraftPersistenceMapper` e `MongoRuleDraftRepositoryAdapter`.
- [x] **T3 — Camada Web REST (`control-plane`):** implementar `RuleDraftController` (`GET`/`PUT /api/v1/engines/{engineKey}/draft`), DTOs `record`, `RuleDraftWebMapper`, extensão do `GlobalExceptionHandler` (`ProblemDetail`) e OpenAPI.
- [x] **T4 — Frontend Angular 22+ (`features/rules/`):** implementar `RulesDraftApiService`, `RuleDraftStore`, `DecisionTableEditorPageComponent`, editores dinâmicos de condição/saída, reordenação acessível por teclado e guarda de saída sem salvar.
- [x] **T5 — Qualidade Completa:** cenários BDD na Camada 3 (DoR), unitários JUnit 6 + AssertJ + Mockito + PITest (`>= 80%`), integração Testcontainers `MongoDBContainer` (`*IT.java`), Vitest + StrykerJS (`>= 75%`) e Playwright E2E.
- [x] **T6 — Documentação & Sync do Cofre:** atualizar OpenAPI, READMEs, `CHANGELOG.md` e Camada 4 da `US-002`.

---

## Camada 3 — Qualidade e Casos de Teste BDD (`garantir-qualidade`)

*(Nota: cenários de mensageria Kafka e DLT são N/A nesta história, pois edições em rascunho permanecem isoladas no Control Plane até a publicação na `US-004`.)*

### 3.1 Cenários BDD (Gherkin)
```gherkin
Funcionalidade: Criação e edição de Tabela de Decisão em rascunho (DRAFT) com condições tipadas e Hit Policy

  Contexto:
    Dado que o motor "elegibilidade-credito" está cadastrado com entradas "idade" (NUMBER), "rendaMensal" (NUMBER), "uf" (STRING), "clienteVip" (BOOLEAN) e "tags" (LIST)
      E com saídas "aprovado" (BOOLEAN), "limiteSugerido" (NUMBER) e "motivo" (STRING)

  Cenário: CT-01 - Criar o primeiro rascunho de Tabela de Decisão para um motor (RN-003, RN-004, RN-005, RN-012)
    Dado que o motor "elegibilidade-credito" ainda não possui rascunho salvo
    Quando o analista grava o primeiro rascunho sem versão prévia com Hit Policy "PRIORITY"
      E define uma regra condicional "regra-vip" com prioridade 100 verificando "idade >= 21", "rendaMensal > 3000.50" e "clienteVip == true"
      E define uma regra fallback "regra-padrao" sem condições com saída "aprovado = false" e "motivo = NAO_ELEGIVEL"
      E define a saída padrão da tabela com "aprovado = false", "limiteSugerido = 0" e "motivo = SEM_REGRA_APLICAVEL"
    Então o rascunho é persistido com sucesso (200) na versão de controle 0
    E as linhas recebem posições ordenadas sequenciais 0 e 1 preservando a precisão decimal dos números

  Cenário: CT-02 - Consultar e atualizar rascunho existente reordenando regras com controle otimista (RN-005)
    Dado que o motor "elegibilidade-credito" possui rascunho salvo na versão de controle 0 com as regras "regra-a" na ordem 0 e "regra-b" na ordem 1
    Quando o analista consulta o rascunho atual do motor "elegibilidade-credito"
      E atualiza o rascunho para Hit Policy "FIRST" invertendo a ordem para "regra-b" seguida de "regra-a" enviando a versão 0
    Então a atualização é confirmada (200) com versão de controle 1
    E a consulta subsequente retorna "regra-b" com ordem 0 e "regra-a" com ordem 1

  Esquema do Cenário: CT-03 - Recusar rascunho que referencie campo inexistente no contrato do motor (RN-003)
    Quando o analista tenta salvar um rascunho para "elegibilidade-credito" contendo "<referenciaInvalida>"
    Então a solicitação deve ser recusada (422) com código "RN-003"
    E o nome do campo inexistente deve ser informado nos detalhes do erro

    Exemplos:
      | referenciaInvalida                                                   |
      | condição referenciando campo de entrada inexistente "scoreSerasa"    |
      | saída de linha referenciando campo de saída inexistente "taxaJuros"  |
      | defaultOutput referenciando campo de saída inexistente "prazoMeses"  |

  Esquema do Cenário: CT-04 - Recusar operadores incompatíveis com o FieldType do campo do contrato (RN-012)
    Quando o analista tenta salvar uma condição no campo "<campo>" (<tipo>) utilizando o operador incompatível "<operadorInvalido>"
    Então a solicitação deve ser recusada (422) com código "INVALID_OPERATOR_FOR_TYPE"

    Exemplos:
      | campo      | tipo    | operadorInvalido |
      | uf         | STRING  | GREATER_THAN     |
      | uf         | STRING  | LESS_OR_EQUAL    |
      | idade      | NUMBER  | CONTAINS         |
      | clienteVip | BOOLEAN | GREATER_OR_EQUAL |
      | clienteVip | BOOLEAN | IN               |
      | clienteVip | BOOLEAN | CONTAINS         |
      | tags       | LIST    | GREATER_THAN     |
      | tags       | LIST    | IN               |

  Esquema do Cenário: CT-05 - Recusar valores de condição ou de saída incompatíveis com o FieldType declarado (RN-012)
    Quando o analista tenta salvar um rascunho contendo "<valorIncompativel>"
    Então a solicitação deve ser recusada (422) com código "<codigoErro>"

    Exemplos:
      | valorIncompativel                                                       | codigoErro              |
      | condição em "idade" (NUMBER) com operador EQUALS e valor textual "abc"  | INVALID_CONDITION_VALUE |
      | condição em "uf" (STRING) com operador IN e lista vazia                 | INVALID_CONDITION_VALUE |
      | condição em "clienteVip" (BOOLEAN) com operador EQUALS e valor "sim"    | INVALID_CONDITION_VALUE |
      | condição em "tags" (LIST) com operador CONTAINS e valor em lista        | INVALID_CONDITION_VALUE |
      | condição em "tags" (LIST) com operador EQUALS e valor escalar "OURO"    | INVALID_CONDITION_VALUE |
      | saída da linha para "aprovado" (BOOLEAN) com valor numérico 123         | INVALID_OUTPUT_VALUE    |
      | saída padrão para "limiteSugerido" (NUMBER) com valor booleano true     | INVALID_OUTPUT_VALUE    |

  Esquema do Cenário: CT-06 - Garantir unicidade de linha fallback, saída mínima por linha e unicidade de IDs de regra (RN-004)
    Quando o analista tenta salvar um rascunho contendo "<violacaoEstrutural>"
    Então a solicitação deve ser recusada (422) com código "<codigoErro>"

    Exemplos:
      | violacaoEstrutural                                            | codigoErro              |
      | duas linhas sem condições (múltiplos fallbacks na tabela)     | INVALID_RULE_DEFINITION |
      | duas linhas com o mesmo identificador "regra-duplicada"       | INVALID_RULE_DEFINITION |
      | uma linha com mapa de saídas vazio                            | INVALID_OUTPUT_VALUE    |

  Cenário: CT-07 - Bloquear alteração incompatível no contrato do motor quando campo estiver em uso no rascunho ativo (RN-011)
    Dado que o motor "elegibilidade-credito" possui um rascunho salvo que utiliza o campo de entrada "rendaMensal" (NUMBER) e o campo de saída "aprovado" (BOOLEAN)
    Quando o usuário tenta atualizar o contrato do motor "elegibilidade-credito" removendo "rendaMensal" ou alterando o tipo de "aprovado" para STRING
    Então a atualização do contrato do motor deve ser recusada com conflito (409) e código "RN-011"
    Mas quando o usuário atualiza o contrato do motor apenas adicionando um novo campo de entrada "canalOrigem" mantendo os campos existentes
    Então a atualização do contrato do motor é aceita (200) sem invalidar o rascunho ativo

  Esquema do Cenário: CT-08 - Validar limites estruturais de regras, condições, itens em IN e prioridade não negativa
    Quando o analista envia um rascunho com "<cenarioLimite>"
    Então o sistema deve responder com status <statusEsperado>

    Exemplos:
      | cenarioLimite                                        | statusEsperado |
      | prioridade igual a 0 e 20 condições válidas na linha | 200            |
      | operador IN com exatamente 100 itens válidos         | 200            |
      | prioridade negativa igual a -1                       | 422            |
      | linha com 21 condições (acima do limite de 20)       | 422            |
      | operador IN com 101 itens (acima do limite de 100)   | 422            |
      | tabela com 501 regras (acima do limite de 500)       | 422            |

  Esquema do Cenário: CT-09 - Tratar motor inexistente, ausência inicial de rascunho no GET e engineKey inválido
    Quando o cliente realiza a chamada "<chamada>"
    Então o sistema responde com erro (<statusHttp>) e código "<codigoErro>"

    Exemplos:
      | chamada                                                       | statusHttp | codigoErro       |
      | GET /api/v1/engines/elegibilidade-credito/draft sem rascunho  | 404        | DRAFT_NOT_FOUND  |
      | GET /api/v1/engines/motor-inexistente/draft                   | 404        | ENGINE_NOT_FOUND |
      | PUT /api/v1/engines/motor-inexistente/draft                   | 404        | ENGINE_NOT_FOUND |
      | GET /api/v1/engines/Chave_Invalida/draft                      | 422        | RN-001           |

  Cenário: CT-10 - Impedir sobrescrita concorrente de rascunho via controle otimista
    Dado que o motor "elegibilidade-credito" já possui rascunho salvo na versão de controle 1
    Quando o Analista B tenta gravar alterações no rascunho enviando a versão obsoleta 0 ou omitindo a versão
    Então a solicitação deve ser recusada com conflito (409) e código "OPTIMISTIC_LOCK_CONFLICT"
    E o rascunho na versão 1 permanece íntegro no banco de dados

  Cenário: CT-11 - Exibir estado vazio no Portal Angular e filtrar operadores compatíveis com o FieldType
    Dado que o motor "elegibilidade-credito" ainda não possui rascunho salvo (404 DRAFT_NOT_FOUND)
    Quando o analista acessa a tela de Tabela de Decisão do motor no Portal
    Então o Portal exibe o estado vazio "Nenhum rascunho criado" com a ação "Criar tabela de decisão"
    Quando o analista inicia a tabela e seleciona o campo booleano "clienteVip" em uma condição
    Então o seletor de operadores apresenta apenas "EQUALS" e "NOT_EQUALS"

  Cenário: CT-12 - Reordenar linhas via teclado e preservar alterações locais ao receber ProblemDetail no Portal Angular
    Dado que o analista está editando duas regras na Tabela de Decisão do motor "elegibilidade-credito"
    Quando o analista aciona o controle acessível "Mover regra 2 para cima" via teclado
    Então a segunda regra passa a ocupar a posição 1 na tabela
    Quando o servidor retorna um erro ProblemDetail (409 ou 422) ao salvar
    Então o Portal exibe o alerta com role="alert" mantendo todas as linhas e condições preenchidas na tela
```

### 3.2 Matriz de Rastreabilidade
| Regra (`RN`) | Critério (`CA`) | Caso BDD (`CT`) | Camada de Teste Automatizado |
| :--- | :--- | :--- | :--- |
| `RN-003` | `CA-01`, `CA-03` | `CT-01`, `CT-03` | Unitário (`RuleContractValidatorTest`, `RuleDraftManagementServiceTest`) + WebMvc (`RuleDraftControllerTest`) + Integração (`RuleDraftControlPlaneIT`) + Vitest (`DecisionTableEditorPage`) |
| `RN-004` | `CA-01`, `CA-02` | `CT-01`, `CT-06`, `CT-08` | Unitário (`RuleContractValidatorTest`, `DecisionTableDefinitionTest`) + WebMvc (`RuleDraftControllerTest`) + Vitest (`RuleDraftStore`, `DecisionTableEditorPage`) |
| `RN-005` | `CA-01`, `CA-04` | `CT-01`, `CT-02`, `CT-12` | Unitário (`DecisionTableDefinitionTest`, `RuleDraftManagementServiceTest`) + Integração (`RuleDraftControlPlaneIT`) + Vitest + Playwright E2E |
| `RN-011` | `CA-03` | `CT-07` | Unitário (`DraftEngineContractCompatibilityAdapterTest`) + Integração (`RuleDraftControlPlaneIT` validando `PUT /api/v1/engines/{engineKey}` com rascunho ativo) |
| `RN-012` | `CA-02`, `CA-03` | `CT-01`, `CT-04`, `CT-05`, `CT-11` | Unitário (`RuleContractValidatorTest`) + WebMvc (`RuleDraftControllerTest`) + Integração (`RuleDraftControlPlaneIT` com `BigDecimal`) + Vitest (`ConditionCellEditorComponent`) |
| `—` | `CA-01`, `CA-04` | `CT-09`, `CT-10`, `CT-11`, `CT-12` | Unitário (`MongoRuleDraftRepositoryAdapterTest`) + WebMvc (`RuleDraftControllerTest`) + Integração (`RuleDraftControlPlaneIT`) + Vitest + Playwright E2E |

### 3.3 Alvos de Qualidade e Mutação
- **Testes Unitários Backend (JUnit 6 + AssertJ + Mockito):** cobertura exaustiva da matriz `FieldType x ConditionOperator`, normalização `BigDecimal`, limites (`500` regras, `20` condições, `100` itens em `IN`, `1` fallback), `DraftEngineContractCompatibilityAdapter` (`RN-011`) e `RuleDraftManagementService`.
- **Mutação Backend (PITest `1.30.2`):** `>= 80%` (meta `>= 85%`) sobre `com.plataformadecisao.core.rule.*` e `com.plataformadecisao.controlplane.ruleset.{domain,application}.*`.
- **Integração Backend (Testcontainers `MongoDBContainer("mongo:8.0")` + `@ServiceConnection`):** `RuleDraftControlPlaneIT.java` validando índice único `idx_rule_drafts_engine_key_unique`, precisão `BigDecimal`, `@Version` (`409 OPTIMISTIC_LOCK_CONFLICT`), bloqueio cruzado `409 RN-011` ao editar contrato de motor com rascunho ativo e `ProblemDetail` RFC 9457.
- **Testes Unitários & Mutação Frontend (Vitest + StrykerJS):** specs para `RulesDraftApiService`, `RuleDraftStore`, `ConditionCellEditorComponent`, `DecisionTableEditorPageComponent` com StrykerJS `>= 75%` (meta `>= 80%`).
- **E2E (Playwright Chromium):** criação de rascunho a partir do estado vazio (`404 DRAFT_NOT_FOUND`), filtragem de operadores por `FieldType`, reordenação de linhas, salvamento com persistência após `page.reload()` e alerta `ProblemDetail`.

### 3.4 Validação do Gate DoR (Checklist Aprovada em 2026-11-20)
- [x] **Camada 1 (Negócio):** narrativa clara, critérios `CA-01`..`CA-04` objetivos e regras `RN-003`, `RN-004`, `RN-005`, `RN-011`, `RN-012` registradas em [regras-negocio.md](../../contexto/regras-negocio.md).
- [x] **Camada 2 (Técnica):** arquitetura alinhada às [ADR-0001](../../contexto/adrs/ADR-0001-arquitetura-multimodulo-control-execution-plane.md) e [ADR-0002](../../contexto/adrs/ADR-0002-modelo-regras-outbox-fanout-runtime.md), contratos REST (`GET`/`PUT /api/v1/engines/{engineKey}/draft`), modelagem MongoDB (`rule_drafts`), impacto Angular (`features/rules/`), RNFs e tarefas `T1`..`T6` detalhadas.
- [x] **Camada 3 (BDD):** cenários `CT-01`..`CT-12` cobrindo fluxo principal, todas as regras (`RN-003`, `RN-004`, `RN-005`, `RN-011`, `RN-012`), fronteiras, concorrência e UX/acessibilidade com matriz de rastreabilidade completa.
- [x] **Fatiamento Vertical:** história pronta e movida para `historias/refinadas/` (DoR aprovado).

---

## Camada 4 — Registro de Entrega e Sincronização (`escrever-documentacao`)

### 4.1 Checklist Definition of Done (DoD)
- [x] Código backend/frontend implementado segundo padrões do Cofre (Java 25 puro no `decision-core`, Spring Boot 4.2.0 Hexagonal no `control-plane`; Angular 22.3.0 Standalone, Zoneless, Signals e `OnPush`)
- [x] Testes unitários verdes e limiares de mutação (PITest `>= 80%` / StrykerJS `>= 75%`) atendidos sem exclusões de domínio ou features
- [x] Testes de integração Testcontainers (`MongoDB 8.0` — `RuleDraftControlPlaneIT`) e Playwright E2E (mock e backend real) verdes
- [x] Executado e validado localmente (`rodar-projeto-local` com Docker Compose + Backend `:8080` + Frontend `:4200`)
- [x] Regras `RN-003` e `RN-011` ativadas em `regras-negocio.md`; `CHANGELOG.md`, `README.md`, `apps/frontend/README.md`, `docs/contratos-rest-control-plane.md` e `estado-sessao.md` sincronizados

### 4.2 Evidências e Documentos Atualizados
- **Comandos executados / Scores observados:**
  - **Backend Unitários + `@WebMvcTest` + Integração Testcontainers (`.\mvnw.cmd verify`):** `BUILD SUCCESS` (`127` testes passando, `0` falhas, `0` skips — `33` em `decision-core`, `87` unitários/`@WebMvcTest` em `control-plane` e `7` testes de integração Testcontainers `mongo:8` em `EngineControlPlaneIT` e `RuleDraftControlPlaneIT`, validando índices `rule_drafts`, `BigDecimal`/`Decimal128`, `@Version` `409 OPTIMISTIC_LOCK_CONFLICT` e bloqueio cruzado `409 RN-011`).
  - **Mutação Backend (PITest `1.30.2`):**
    - `decision-core`: **95%** *mutation score* (`133/140` mutantes mortos, Line Coverage `332/337 = 99%`, `0` sem cobertura).
    - `control-plane`: **97%** *mutation score* (`99/102` mutantes mortos, Line Coverage `243/243 = 100%`, `0` sem cobertura).
  - **Pureza Hexagonal Backend:** `0` imports proibidos (`org.springframework`, `tools.jackson`, `com.fasterxml`, `jakarta.`) em `decision-core` e em `{engine,ruleset}/{domain,application}`.
  - **Frontend Unitários (`npm.cmd test`):** `18` arquivos / `52` testes Vitest passando (`0` falhas, `0` skips).
  - **Frontend Build (`npm.cmd run build`):** `Application bundle generation complete` (`0` erros, chunk lazy `decision-table-editor-page` gerado).
  - **Mutação Frontend (`npm.cmd run test:mutation` — StrykerJS):** **84,87%** *mutation score* geral (`729` mortos, `125` sobreviventes, `5` sem cobertura) e **80,28%** na feature `features/rules/` (`rule-draft.store.ts` `97,22%`, `rules-draft-api.service.ts` `100%`, `hit-policy-selector.component.ts` `100%`, `rule-draft.model.ts` `94,00%`, `decision-table-editor.page.ts` `65,36%`).
  - **Frontend E2E (`npm.cmd run test:e2e` — Playwright Chromium):** `4/4` cenários passando nos modos **mock** (`8.0s`) e **backend real + MongoDB 8** (`$env:E2E_LIVE_BACKEND='true'`, `6.4s`), cobrindo `engines.spec.ts` (`2/2`) e `rules.spec.ts` (`2/2`: estado vazio `404 DRAFT_NOT_FOUND`, filtro de operadores por `FieldType`, reordenação acessível, persistência `v0 -> v1` após `page.reload()` e preservação do editor em erro `422 INVALID_RULE_DEFINITION`).
  - **Execução Local (`rodar-projeto-local`):** `docker compose ps` (`local-mongodb` e `local-kafka` `healthy`) e `healthcheck-local.ps1 -Projeto plataforma-decisao` validando MongoDB `:27017` `UP`, Kafka `:9092` `UP`, Kafka UI `:8085` `UP (200)`, Backend `:8080/actuator/health` `UP (200)` e Angular `:4200` `UP (200)`.
- **Arquivos atualizados no Projeto / Cofre:**
  - [regras-negocio.md](../../contexto/regras-negocio.md) (`RN-003` e `RN-011` -> `ativa`)
  - [README.md](../../README.md)
  - [CHANGELOG.md](../../CHANGELOG.md)
  - [contratos-rest-control-plane.md](../../docs/contratos-rest-control-plane.md)
  - [apps/backend/README.md](../../apps/backend/README.md)
  - [apps/frontend/README.md](../../apps/frontend/README.md)
  - [estado-sessao.md](../../contexto/estado-sessao.md)
