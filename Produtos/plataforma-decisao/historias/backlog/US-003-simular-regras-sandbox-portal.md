---
id: US-003
epico: EP-001
titulo: "Simular execução de regras no Sandbox do portal antes de publicar"
status: backlog
prioridade: alta
regras_negocio: [RN-004, RN-005, RN-009, RN-012]
adrs: [ADR-0001, ADR-0002]
atualizado_em: 2026-11-20
tags: [historia, control-plane, sandbox, simulacao]
---

# US-003 — Simular execução de regras no Sandbox do portal antes de publicar

> **História Evolutiva em 4 Camadas:** Consulte [quality-gates.md](../../../../vault/04-qualidade/quality-gates.md) para validar DoR e DoD.

---

## Camada 1 — Visão de Negócio (`criar-historia-negocio`)

### 1.1 Contexto e Valor de Negócio
Alterar regras sem testá-las gera alto risco de erro em produção. O Sandbox permite que o Analista valide o comportamento real da Tabela de Decisão diretamente no Portal, enxergando exatamente qual linha casou e qual saída foi produzida antes de publicar.

### 1.2 Narrativa da História
- **Como** Analista de Regras de Negócio (`PER-01`)
- **Quero** informar um payload JSON de teste no Sandbox do Portal e simular a execução contra o rascunho (`DRAFT`) ou uma versão publicada do motor
- **Para que** eu tenha certeza de que as condições, prioridades e fallback funcionam como esperado antes de distribuir para os containers em produção.

### 1.3 Regras de Negócio Vinculadas
*(Registradas em [regras-negocio.md](../../contexto/regras-negocio.md))*
- `RN-004`: Avaliação `AND` intralinha, campo opcional ausente -> `false` e suporte a fallback único.
- `RN-005`: Resolução por *Hit Policy* (`FIRST` ou `PRIORITY`, desempate por menor `order`) ignorando linhas desabilitadas.
- `RN-009`: Quando nenhuma linha casa e não há fallback, retornar `matched = false` e saída padrão sem erro.
- `RN-012`: Operadores e comparação numérica exata (`BigDecimal`) compatíveis com `FieldType`.

### 1.4 Critérios de Aceite de Negócio
- `CA-01`: Na tela do motor no Portal, o analista informa valores para os campos de entrada (via formulário dinâmico ou editor JSON) e aciona "Simular".
- `CA-02`: O Portal retorna o resultado da decisão (`output`), se houve match (`matched: true/false`), o ID/descrição da linha vencedora e quais linhas foram avaliadas.
- `CA-03`: A simulação no Sandbox é *read-only* e não gera efeitos colaterais em produção (não altera versões ativas nos containers isolados, não grava coleções e não publica eventos Kafka).

### 1.5 Escopo, Fora de Escopo e Dependências
- **Inclui:** Núcleo de avaliação de Tabela de Decisão em domínio puro + endpoint de simulação no Control Plane + painel Sandbox no Angular.
- **Não inclui (fora de escopo desta fatia):** Execução em lote (batch CSV), testes automatizados salvos no portal e trilha persistida de auditoria em produção (fora de escopo do MVP conforme [visao-produto.md](../../contexto/visao-produto.md)).
- **Dependências:** `US-002` (rascunho de tabela de decisão).

---

## Camada 2 — Refinamento Técnico / Engenharia de Software (`refinar-historia-tecnica`)

### 2.1 Análise de Impacto Arquitetural
- **Decisões Arquiteturais / ADRs:** [ADR-0001](../../contexto/adrs/ADR-0001-arquitetura-multimodulo-control-execution-plane.md) (paridade Sandbox vs Execution Plane via `decision-core`) e [ADR-0002](../../contexto/adrs/ADR-0002-modelo-regras-outbox-fanout-runtime.md) (semântica determinística de avaliação, comparação `BigDecimal` e campos opcionais ausentes).
- **Módulo `decision-core` (Java 25 puro — **100% reutilizado pelo `engine-runtime` na `US-005`**):**
  - Pacote `com.plataformadecisao.core.evaluation`:
    - `RuleEvaluator` (interface funcional + `DecisionTableEvaluator` com despacho via *pattern matching* sobre `sealed interface RuleDefinition`).
    - `InputPayloadValidator`: valida mapa de entrada contra `EngineContract.inputFields()`:
      - Campos com `required = true` devem existir e não ser nulos;
      - Tipos validados estritamente (`STRING`, `NUMBER` -> `BigDecimal` finito via `Number`/`String`? não: apenas JSON number convertível em `BigDecimal` sem `NaN`/`Infinity`, `BOOLEAN`, `LIST`);
      - Campos extras não declarados no contrato são ignorados (*backward compatibility*);
      - Lança `InvalidEvaluationInputException` (`INVALID_EVALUATION_INPUT`) com a lista de violações por campo.
    - **Semântica Determinística de Avaliação (`RN-004`, `RN-005`, `RN-009`):**
      - Linhas desabilitadas (`enabled = false`) são ignoradas e registradas no trace como `SKIPPED_DISABLED`.
      - Dentro de cada linha condicional, todas as condições são avaliadas com operador lógico `AND` (`RN-004`). Se o campo opcional referido pela condição estiver ausente ou nulo no payload, a condição avalia para `false` (inclusive para `NOT_EQUALS`).
      - Comparações numéricas usam `BigDecimal.compareTo(...) == 0` (ex.: `100` equivale a `100.00`).
      - Linhas condicionais vencedoras obedecem à `HitPolicy`:
        - `FIRST`: vence a primeira linha satisfeita na ordem `0..N-1`;
        - `PRIORITY`: vence a linha satisfeita com maior `priority` (empates resolvidos pela menor posição `order` na tabela).
      - A linha fallback (`conditions` vazia) só é acionada se nenhuma linha condicional for satisfeita (`matched = true`, `fallbackApplied = true`, `appliedRuleId = fallback.id`).
      - Se nenhuma linha condicional e nenhuma linha fallback for satisfeita, retorna `matched = false`, `fallbackApplied = false`, `appliedRuleId = null` e `output = defaultOutput` (ou mapa vazio se `defaultOutput` for nulo) sem lançar erro (`RN-009`).
    - Modelos de saída puros (`record`): `ConditionEvaluationTrace` (`field`, `operator`, `expectedValue`, `actualValue`, `satisfied`), `RuleEvaluationTrace` (`ruleId`, `order`, `priority`, `description`, `status` [`MATCHED` | `NOT_MATCHED` | `SKIPPED_DISABLED` | `SKIPPED_AFTER_FIRST`], `fallback`, `conditionResults`), `EvaluationResult` (`matched`, `fallbackApplied`, `appliedRuleId`, `appliedRuleDescription`, `output`, `evaluatedRules`, `durationMicros`).
- **Módulo `control-plane` (Spring Boot 4.2.0 `:8080`, novo bounded context `com.plataformadecisao.controlplane.sandbox`):**
  - `domain/model`: `SimulationTarget` (`DRAFT`, `PUBLISHED`), `SimulationCommand`, `SimulationOutcome`.
  - `domain/exception`: `PublishedSnapshotNotFoundException` (`SNAPSHOT_NOT_FOUND`).
  - `domain/port/in`: `SimulateRuleUseCase`.
  - `domain/port/out`: `EngineLookupPort`, `RuleDraftReaderPort`, `PublishedSnapshotReaderPort` (porta preparada para `target = PUBLISHED`; enquanto a `US-004` não for implementada, o adaptador padrão retorna `Optional.empty()` gerando `404 SNAPSHOT_NOT_FOUND`).
  - `application/service`: `SandboxSimulationService` — executa validação de contrato/rascunho (`RN-003`) + avaliação em memória sem qualquer escrita em banco ou publicação no Kafka (`CA-03`).
  - `adapter/in/web`: `SandboxController`, DTOs `record`, `SandboxWebMapper`.
- **Módulo Frontend (`Produtos/plataforma-decisao/apps/frontend/src/app/features/sandbox/`):**
  - Painel interativo `/engines/:engineKey/sandbox`.

---

### 2.2 Contratos REST (OpenAPI)
**Headers padrão:** `Content-Type: application/json` e propagação de `X-Correlation-Id`.

| Método e Rota | Request DTO | Response (`2xx`) | Erros (`ProblemDetail`) | Idempotência |
| :--- | :--- | :--- | :--- | :--- |
| `POST /api/v1/engines/{engineKey}/simulate` | `SimulationRequest` | `200 OK` (`SimulationResponse`) | `400`, `404`, `422` | Sim (execução pura *stateless*, sem efeitos colaterais) |

#### Exemplo `POST /api/v1/engines/elegibilidade-credito/simulate` (`SimulationRequest`)
```json
{
  "target": "DRAFT",
  "versionNumber": null,
  "input": {
    "idade": 28,
    "rendaMensal": 6500.00,
    "scoreCredito": 810
  }
}
```
*(Quando `target` for omitido, assume `"DRAFT"`. Quando `target = "PUBLISHED"` e `versionNumber` for `null`, utiliza a última versão publicada do motor.)*

#### Exemplo Response `200 OK` (`SimulationResponse` — Match)
```json
{
  "engineKey": "elegibilidade-credito",
  "target": "DRAFT",
  "ruleVersion": null,
  "matched": true,
  "fallbackApplied": false,
  "appliedRuleId": "regra-vip-score-alto",
  "appliedRuleDescription": "Aprovação automática para score alto e renda compatível",
  "output": {
    "aprovado": true,
    "limiteSugerido": 15000.00,
    "motivo": "APROVADO_SCORE_ALTO"
  },
  "evaluatedRules": [
    {
      "ruleId": "regra-vip-score-alto",
      "order": 0,
      "priority": 100,
      "description": "Aprovação automática para score alto e renda compatível",
      "status": "MATCHED",
      "fallback": false,
      "conditionResults": [
        { "field": "idade", "operator": "GREATER_OR_EQUAL", "expectedValue": 21, "actualValue": 28, "satisfied": true },
        { "field": "scoreCredito", "operator": "GREATER_OR_EQUAL", "expectedValue": 750, "actualValue": 810, "satisfied": true },
        { "field": "rendaMensal", "operator": "GREATER_THAN", "expectedValue": 3000.00, "actualValue": 6500.00, "satisfied": true }
      ]
    }
  ],
  "evaluationTimeMs": 1.42
}
```

#### Exemplo Response `200 OK` (`SimulationResponse` — Sem Match e Sem Fallback, `RN-009`)
```json
{
  "engineKey": "elegibilidade-credito",
  "target": "DRAFT",
  "ruleVersion": null,
  "matched": false,
  "fallbackApplied": false,
  "appliedRuleId": null,
  "appliedRuleDescription": null,
  "output": {
    "aprovado": false,
    "limiteSugerido": 0,
    "motivo": "SEM_REGRA_APLICAVEL"
  },
  "evaluatedRules": [],
  "evaluationTimeMs": 0.65
}
```

#### Mapeamento de Erros (`ProblemDetail` — RFC 9457)
| Status | `code` | Cenário |
| :--- | :--- | :--- |
| `400 Bad Request` | `VALIDATION_ERROR` | JSON malformado, `input` nulo/ausente ou `target` inválido |
| `404 Not Found` | `ENGINE_NOT_FOUND` | `engineKey` não cadastrado |
| `404 Not Found` | `DRAFT_NOT_FOUND` | Simulação em `DRAFT` para motor sem rascunho criado |
| `404 Not Found` | `SNAPSHOT_NOT_FOUND` | Simulação em `PUBLISHED` sem versão publicada ou versão solicitada inexistente |
| `422 Unprocessable Entity` | `RN-001` | `engineKey` fora do padrão `kebab-case` |
| `422 Unprocessable Entity` | `RN-003` | Rascunho armazenado contém referência incompatível com o contrato atual do motor |
| `422 Unprocessable Entity` | `INVALID_EVALUATION_INPUT` | Campo obrigatório do contrato ausente ou valor com tipo incompatível em `input` |

---

### 2.3 Mensageria Kafka (KRaft)
- **Tópicos produzidos:** N/A na `US-003` *(simulação no Sandbox não publica eventos no Kafka nem altera estado nos containers isolados — `CA-03`)*.
- **Tópicos consumidos:** N/A na `US-003`.
- **Partition Key / Retry / DLT / Idempotência:** N/A na `US-003`.

---

### 2.4 Modelagem MongoDB
- **Coleções impactadas:** somente leitura em `engines` (`US-001`), `rule_drafts` (`US-002`) e, após entrega da `US-004`, `rule_snapshots`.
- **Escritas / Coleções novas:** Nenhuma — o Sandbox é estritamente *read-only* e não grava logs de auditoria de produção no banco (`CA-03`).
- **Índices obrigatórios:** reutiliza `idx_engines_engine_key_unique` e `idx_rule_drafts_engine_key_unique`.

---

### 2.5 Impacto Frontend Angular 22+
- **Rotas (lazy-loaded):**
  - `/engines/:engineKey/sandbox` (`SandboxPageComponent`) — acessível pelo detalhe do motor (`/engines/:engineKey`), pelo editor de rascunho e pelo histórico de versões (suportando query params `?target=PUBLISHED&version=N`).
- **Componentes Smart (`pages/`) & Presentational (`ui/`):**
  - **Page:** `SandboxPageComponent`.
  - **UI (`features/sandbox/ui/`):**
    - `SandboxTargetSelectorComponent` (alterna `DRAFT` vs `PUBLISHED` + seleção de versão publicada disponível).
    - `DynamicInputFormComponent` (gera campos tipados dinamicamente a partir de `EngineContract.inputFields()` com indicação de obrigatório) sincronizado bidirecionalmente com `JsonPayloadEditorComponent`.
    - `SimulationResultPanelComponent` (destaca `matched`, badge `Fallback aplicado` quando verdadeiro, `appliedRuleId`, `output` formatado e tabela detalhada de `evaluatedRules` com status por condição).
- **Store / Service (`data/`) & Signals:**
  - `SandboxApiService` usando `inject(HttpClient)`.
  - `SandboxStore` gerenciando `target`, `versionNumber`, `inputPayload`, `inputMode` (`'FORM' | 'JSON'`), `running`, `result`, `error` (`ProblemDetail | null`) e `canSimulate` (`computed()`).
- **UX, Erros & Acessibilidade:**
  - Alternância Formulário <-> JSON via abas com `role="tablist"` / `aria-selected`; feedback imediato de erro de sintaxe JSON antes de enviar ao backend.
  - Região `aria-live="polite"` anunciando conclusão da simulação (`"Simulação concluída: regra aplicada..."` ou `"Nenhuma regra casou"`), estado `loading` (`aria-busy="true"`), aviso explícito de que o Sandbox não afeta produção e `ProblemDetailAlertComponent` (`role="alert"`).

---

### 2.6 Requisitos Não Funcionais (Segurança, Performance, Observabilidade)
- **Segurança & Validação:** validação estrita do payload `input` contra o contrato antes de avaliar; limite máximo de tamanho de requisição JSON (`64 KB`) para evitar abuso no Control Plane; zero avaliação de scripts dinâmicos (avaliação 100% estruturada sobre AST/condições tipadas).
- **Performance & Limites:** execução determinística em memória com complexidade linear $O(R \cdot C)$ sobre regras (`<= 500`) e condições (`<= 20`) — tempo esperado `< 5 ms` após carregamento do documento; mede `evaluationTimeMs` com `System.nanoTime()`.
- **Observabilidade (Logs/Métricas/Tracing):** propaga `correlationId`; logs SLF4J registram apenas `engineKey`, `target`, `ruleVersion`, `matched`, `appliedRuleId` e `evaluationTimeMs` — proibido logar valores de `input` ou `output` (LGPD).

---

### 2.7 Decomposição em Tarefas Técnicas
- [ ] **T1 — Avaliador Puro (`decision-core`) & Aplicação (`control-plane`):** implementar `InputPayloadValidator`, `DecisionTableEvaluator`, `EvaluationResult`, `RuleEvaluationTrace`, `InvalidEvaluationInputException` no `decision-core`, e `SandboxSimulationService` + `PublishedSnapshotReaderPort` no `control-plane`.
- [ ] **T2 — Integração Leitura (`control-plane`):** conectar `RuleDraftReaderPort` a `rule_drafts` e stub/leitura de `PublishedSnapshotReaderPort` (preparado para `US-004`) garantindo zero escrita no MongoDB.
- [ ] **T3 — Camada Web REST (`control-plane`):** implementar `SandboxController` (`POST /api/v1/engines/{engineKey}/simulate`), DTOs `record`, `SandboxWebMapper`, tratamento de `InvalidEvaluationInputException` / `PublishedSnapshotNotFoundException` no `GlobalExceptionHandler` e OpenAPI.
- [ ] **T4 — Frontend Angular 22+ (`features/sandbox/`):** implementar `SandboxApiService`, `SandboxStore`, `SandboxPageComponent`, formulário dinâmico sincronizado com editor JSON e painel detalhado de rastreio das regras avaliadas.
- [ ] **T5 — Qualidade Completa:** cenários BDD na Camada 3 (DoR), unitários JUnit 6 + AssertJ + Mockito cobrindo toda a matriz de operadores, `BigDecimal`, desempates, fallback e `RN-009`, PITest (`>= 80%`), Testcontainers `*IT.java`, Vitest + StrykerJS (`>= 75%`) e Playwright E2E.
- [ ] **T6 — Documentação & Sync do Cofre:** atualizar OpenAPI, READMEs, `CHANGELOG.md` e Camada 4 da `US-003`.

---

## Camada 3 — Qualidade e Casos de Teste BDD (`garantir-qualidade`)
*(Pendente)*

---

## Camada 4 — Registro de Entrega e Sincronização (`escrever-documentacao`)
*(Pendente)*
