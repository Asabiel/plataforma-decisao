---
id: US-003
epico: EP-001
titulo: "Simular execução de regras no Sandbox do portal antes de publicar"
status: concluida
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
      - Tipos validados estritamente (`STRING`, `NUMBER` -> `BigDecimal` finito via número JSON válido, rejeitando textos numéricos, `NaN` e `Infinity`, `BOOLEAN`, `LIST`);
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
- [x] **T1 — Avaliador Puro (`decision-core`) & Aplicação (`control-plane`):** implementar `InputPayloadValidator`, `DecisionTableEvaluator`, `EvaluationResult`, `RuleEvaluationTrace`, `InvalidEvaluationInputException` no `decision-core`, e `SandboxSimulationService` + `PublishedSnapshotReaderPort` no `control-plane`.
- [x] **T2 — Integração Leitura (`control-plane`):** conectar `RuleDraftReaderPort` a `rule_drafts` e stub/leitura de `PublishedSnapshotReaderPort` (preparado para `US-004`) garantindo zero escrita no MongoDB.
- [x] **T3 — Camada Web REST (`control-plane`):** implementar `SandboxController` (`POST /api/v1/engines/{engineKey}/simulate`), DTOs `record`, `SandboxWebMapper`, tratamento de `InvalidEvaluationInputException` / `PublishedSnapshotNotFoundException` no `GlobalExceptionHandler` e OpenAPI.
- [x] **T4 — Frontend Angular 22+ (`features/sandbox/`):** implementar `SandboxApiService`, `SandboxStore`, `SandboxPageComponent`, formulário dinâmico sincronizado com editor JSON e painel detalhado de rastreio das regras avaliadas.
- [x] **T5 — Qualidade Completa:** cenários BDD na Camada 3 (DoR), unitários JUnit 6 + AssertJ + Mockito cobrindo toda a matriz de operadores, `BigDecimal`, desempates, fallback e `RN-009`, PITest (`>= 80%`), Testcontainers `*IT.java`, Vitest + StrykerJS (`>= 75%`) e Playwright E2E.
- [x] **T6 — Documentação & Sync do Cofre:** atualizar OpenAPI, READMEs, `CHANGELOG.md` e Camada 4 da `US-003`.

---

## Camada 3 — Qualidade e Casos de Teste BDD (`garantir-qualidade`)

*(Nota: cenários de mensageria Kafka e DLT são N/A nesta história, pois a simulação no Sandbox é síncrona, stateless e read-only — `CA-03`.)*

### 3.1 Cenários BDD (Gherkin)
```gherkin
Funcionalidade: Simulação de execução de Tabela de Decisão no Sandbox do Portal

  Contexto:
    Dado que o motor "elegibilidade-credito" está cadastrado com entradas "idade" (NUMBER, obrigatório), "rendaMensal" (NUMBER, obrigatório) e "clienteVip" (BOOLEAN, opcional)
      E com saídas "aprovado" (BOOLEAN), "limiteSugerido" (NUMBER) e "motivo" (STRING)

  Cenário: CT-01 - Simular execução no Sandbox contra o rascunho ativo com match e trace detalhado (RN-004, RN-005, CA-01, CA-02)
    Dado que o motor "elegibilidade-credito" possui rascunho ativo (DRAFT) com Hit Policy "PRIORITY"
      E a regra "regra-vip" (prioridade 100) exige "idade >= 21" e "rendaMensal > 3000.00" retornando "aprovado = true, limiteSugerido = 15000.00"
    Quando o analista aciona a simulação com target "DRAFT" informando "idade = 28", "rendaMensal = 6500.00" e "clienteVip = true"
    Então a simulação retorna status 200 com "matched = true", "fallbackApplied = false" e "appliedRuleId = regra-vip"
    E retorna a saída "aprovado = true" e "limiteSugerido = 15000.00"
    E a lista "evaluatedRules" detalha o resultado de cada condição e regra avaliada junto com "evaluationTimeMs"

  Cenário: CT-02 - Garantir comparação numérica decimal exata BigDecimal e operador AND intralinha (RN-004, RN-012)
    Dado que uma regra no rascunho exige "rendaMensal EQUALS 3000.5" e "idade GREATER_OR_EQUAL 21"
    Quando o analista simula com "idade = 21" e "rendaMensal = 3000.50"
    Então a condição numérica é satisfeita ("matched = true") via comparação exata BigDecimal
    Mas quando o analista simula com "idade = 20" e "rendaMensal = 3000.50"
    Então a regra não casa porque todas as condições da linha usam combinação lógica AND

  Cenário: CT-03 - Avaliar campo opcional ausente ou nulo como falso, inclusive para NOT_EQUALS (RN-004)
    Dado que uma regra no rascunho possui condição "clienteVip NOT_EQUALS true"
    Quando o analista simula omitindo o campo opcional "clienteVip" (ou enviando null)
    Então a condição sobre "clienteVip" avalia para "false" e a regra não casa

  Esquema do Cenário: CT-04 - Resolver conflitos segundo Hit Policy FIRST ou PRIORITY e ignorar regras desabilitadas (RN-005)
    Dado que o rascunho possui as regras "r1" (ordem 0, prioridade 10, habilitada="<r1Habilitada>"), "r2" (ordem 1, prioridade 100, habilitada="true") e "r3" (ordem 2, prioridade 100, habilitada="true"), todas satisfeitas pelo input
    Quando o analista simula com Hit Policy "<hitPolicy>"
    Então a regra aplicada deve ser "<regraVencedora>"

    Exemplos:
      | hitPolicy | r1Habilitada | regraVencedora |
      | FIRST     | true         | r1             |
      | FIRST     | false        | r2             |
      | PRIORITY  | true         | r2             |

  Cenário: CT-05 - Acionar linha fallback ou retornar matched=false com defaultOutput quando nenhuma regra casar (RN-004, RN-009)
    Dado que nenhuma regra condicional do rascunho é satisfeita para o input informado
    Quando existe uma linha fallback sem condições na tabela
    Então a simulação retorna "matched = true", "fallbackApplied = true" e a saída da linha fallback
    Mas quando não existe linha fallback (ou a tabela está vazia com 0 regras) e há "defaultOutput" configurado
    Então a simulação retorna status 200 com "matched = false", "fallbackApplied = false", "appliedRuleId = null" e "output = defaultOutput"

  Cenário: CT-06 - Garantir simulação estritamente read-only sem escrita em banco ou publicação Kafka (CA-03)
    Dado que o motor "elegibilidade-credito" possui rascunho na versão 2 e nenhum snapshot publicado alterado
    Quando o analista executa múltiplas simulações no Sandbox com "target = DRAFT"
    Então nenhuma escrita é realizada nas coleções do MongoDB e nenhum evento é publicado no Kafka
    E a versão do rascunho permanece inalterada em 2

  Esquema do Cenário: CT-07 - Validar payload de entrada contra o contrato do motor e ignorar campos extras (RN-012)
    Quando o analista simula no Sandbox com o payload "<situacaoInput>"
    Então a resposta deve ser status <statusHttp> com código "<codigoErro>"

    Exemplos:
      | situacaoInput                                                               | statusHttp | codigoErro               |
      | campo obrigatório "idade" ausente                                           | 422        | INVALID_EVALUATION_INPUT |
      | campo "idade" (NUMBER) informado como string textual "28"                   | 422        | INVALID_EVALUATION_INPUT |
      | campo extra não declarado no contrato "canalTeste" junto com input válido   | 200        | —                        |
      | JSON malformado ou objeto "input" nulo                                      | 400        | VALIDATION_ERROR         |

  Esquema do Cenário: CT-08 - Tratar recursos ausentes e targets inválidos no Sandbox
    Quando o analista envia uma simulação para "<cenario>"
    Então o sistema responde com status <statusHttp> e código "<codigoErro>"

    Exemplos:
      | cenario                                                        | statusHttp | codigoErro         |
      | motor inexistente "motor-fantasma"                             | 404        | ENGINE_NOT_FOUND   |
      | target "DRAFT" em motor sem rascunho salvo                     | 404        | DRAFT_NOT_FOUND    |
      | target "PUBLISHED" em motor sem versão publicada               | 404        | SNAPSHOT_NOT_FOUND |
      | engineKey inválido "Motor_Invalido"                            | 422        | RN-001             |

  Cenário: CT-09 - Simular alternando entre Formulário Dinâmico e Editor JSON de forma acessível no Portal Angular
    Dado que o analista acessou a rota "/engines/elegibilidade-credito/sandbox"
    Quando o analista preenche os campos no formulário dinâmico, alterna para a aba JSON e aciona "Simular"
    Então o Portal anuncia o resultado na região aria-live="polite" exibindo o status "matched", saída e tabela de regras avaliadas
    E exibe claramente o aviso de que a simulação no Sandbox não altera regras em produção
```

### 3.2 Matriz de Rastreabilidade
| Regra (`RN`) | Critério (`CA`) | Caso BDD (`CT`) | Camada de Teste Automatizado |
| :--- | :--- | :--- | :--- |
| `RN-004` | `CA-01`, `CA-02` | `CT-01`, `CT-02`, `CT-03`, `CT-05` | Unitário (`DecisionTableEvaluatorTest`) + Integração (`SandboxControlPlaneIT`) |
| `RN-005` | `CA-02` | `CT-01`, `CT-04` | Unitário (`DecisionTableEvaluatorTest`, `SandboxSimulationServiceTest`) + Integração (`SandboxControlPlaneIT`) |
| `RN-009` | `CA-02` | `CT-05` | Unitário (`DecisionTableEvaluatorTest`) + WebMvc (`SandboxControllerTest`) |
| `RN-012` | `CA-01`, `CA-02` | `CT-02`, `CT-07` | Unitário (`InputPayloadValidatorTest`, `DecisionTableEvaluatorTest`) + WebMvc (`SandboxControllerTest`) |
| `—` | `CA-03` | `CT-06`, `CT-08`, `CT-09` | Unitário (`SandboxSimulationServiceTest`) + Integração (`SandboxControlPlaneIT`) + Vitest (`SandboxPage`) + Playwright E2E |

### 3.3 Alvos de Qualidade e Mutação
- **Testes Unitários Backend (JUnit 6 + AssertJ + Mockito):** 100% da matriz `FieldType x ConditionOperator` em `DecisionTableEvaluator`, precisão `BigDecimal`, desempates `PRIORITY` por `order`, `SKIPPED_DISABLED`, `SKIPPED_AFTER_FIRST`, fallback e `InputPayloadValidator`.
- **Mutação Backend (PITest `1.30.2`):** `>= 80%` (meta `>= 85%`) sobre `com.plataformadecisao.core.evaluation.*` e `com.plataformadecisao.controlplane.sandbox.{domain,application}.*`.
- **Integração Backend (Testcontainers `MongoDBContainer("mongo:8")` + `@ServiceConnection`):** `SandboxControlPlaneIT.java` validando leitura de `engines` e `rule_drafts` sem escrita no MongoDB, `evaluationTimeMs` e `ProblemDetail`.
- **Testes Unitários & Mutação Frontend (Vitest + StrykerJS):** specs para `SandboxApiService`, `SandboxStore`, `DynamicInputFormComponent` e `SandboxPageComponent` com StrykerJS `>= 75%` (meta `>= 80%`).
- **E2E (Playwright Chromium):** preenchimento dinâmico/JSON, disparo de simulação, renderização do trace de regras e anúncio acessível.

### 3.4 Validação do Gate DoR (Checklist Aprovada em 2026-11-20)
- [x] **Camada 1 (Negócio):** narrativa clara, critérios `CA-01`..`CA-03` objetivos e regras `RN-004`, `RN-005`, `RN-009`, `RN-012` registradas em [regras-negocio.md](../../contexto/regras-negocio.md).
- [x] **Camada 2 (Técnica):** arquitetura em `decision-core` (`com.plataformadecisao.core.evaluation`), `control-plane` (`sandbox`), contrato `POST /api/v1/engines/{engineKey}/simulate`, impacto Angular (`features/sandbox/`), RNFs e tarefas `T1`..`T6` completos.
- [x] **Camada 3 (BDD):** cenários `CT-01`..`CT-09` cobrindo feliz, regras, limites, erros, read-only e acessibilidade com matriz de rastreabilidade.
- [x] **Fatiamento Vertical:** história pronta e movida para `historias/refinadas/` (DoR aprovado).

---

## Camada 4 — Registro de Entrega e Sincronização (`escrever-documentacao`)

### 4.1 Checklist Definition of Done (DoD)
- [x] Código backend/frontend implementado segundo padrões do Cofre (Java 25 puro em `decision-core` com pacote `evaluation` + `NumericValues`; Spring Boot 4.2.0 Hexagonal em `control-plane` com contexto `sandbox`; Angular 22.3.0 Standalone, Zoneless, Signals e `OnPush`)
- [x] Testes unitários verdes e limiares de mutação (PITest `>= 80%` / StrykerJS `>= 75%`) atendidos sem exclusões de domínio ou features
- [x] Testes de integração Testcontainers (`MongoDB 8.0` — `SandboxControlPlaneIT`) e Playwright E2E (mock e backend real) verdes
- [x] Executado e validado localmente (`rodar-projeto-local` com Docker Compose + Backend `:8080` + Frontend `:4200`)
- [x] Regras `RN-004`, `RN-005`, `RN-009` e `RN-012` ativadas em `regras-negocio.md`; `CHANGELOG.md`, `README.md`, `apps/backend/README.md`, `apps/frontend/README.md`, `docs/contratos-rest-control-plane.md` e `estado-sessao.md` sincronizados

### 4.2 Evidências e Documentos Atualizados
- **Comandos executados / Scores observados:**
  - **Backend Unitários + `@WebMvcTest` + Integração Testcontainers (`.\mvnw.cmd verify`):** `BUILD SUCCESS` (`145` testes passando, `0` falhas, `0` skips — `44` em `decision-core`, `92` unitários/`@WebMvcTest` em `control-plane` e `9` testes de integração Testcontainers `mongo:8` em `EngineControlPlaneIT`, `RuleDraftControlPlaneIT` e `SandboxControlPlaneIT`).
  - **Mutação Backend (PITest `1.30.2`):**
    - `decision-core`: **90%** *mutation score* (`217/241` mutantes mortos, Line Coverage `545/560 = 97%`, `Test strength 91%`).
    - `control-plane`: **94%** *mutation score* (`110/117` mutantes mortos, Line Coverage `299/299 = 100%`, `0` sem cobertura).
  - **Pureza Hexagonal Backend:** `0` imports proibidos (`org.springframework`, `tools.jackson`, `com.fasterxml`, `jakarta.`) em `decision-core` e em `{engine,ruleset,sandbox}/{domain,application}`.
  - **Frontend Unitários (`npm.cmd test`):** `23` arquivos / `62` testes Vitest passando (`0` falhas, `0` skips).
  - **Frontend Build (`npm.cmd run build`):** `Application bundle generation complete` (`0` erros, lazy chunk `sandbox-page` gerado).
  - **Auditoria Angular 22+:** `0` ocorrências de `NgModule`, `*ngIf`, `*ngFor` ou `BehaviorSubject`.
  - **Mutação Frontend (`npm.cmd run test:mutation` — StrykerJS):** **82,99%** *mutation score* geral (`888` mortos, `167` sobreviventes, `15` sem cobertura) e **75,36%** na feature `features/sandbox/` (`sandbox-api.service.ts` `100%`, `sandbox.model.ts` `94,55%`, `sandbox.store.ts` `90,20%`, `simulation-result-panel.component.ts` `63,64%`, `sandbox.page.ts` `56,52%`).
  - **Frontend E2E (`npm.cmd run test:e2e` — Playwright Chromium):** `6/6` cenários passando nos modos **mock** (`11.2s`) e **backend real + MongoDB 8** (`$env:E2E_LIVE_BACKEND='true'`, `10.6s`), cobrindo `engines.spec.ts` (`2/2`), `rules.spec.ts` (`2/2`) e `sandbox.spec.ts` (`2/2`: formulário dinâmico sincronizado com aba Editor JSON, comparação `BigDecimal`, fallback, saída padrão `RN-009` e `404 SNAPSHOT_NOT_FOUND`).
  - **Execução Local (`rodar-projeto-local`):** `docker compose ps` (`local-mongodb` e `local-kafka` `healthy`) e `healthcheck-local.ps1 -Projeto plataforma-decisao` validando MongoDB `:27017` `UP`, Kafka `:9092` `UP`, Kafka UI `:8085` `UP (200)`, Backend `:8080/actuator/health` `UP (200)` e Angular `:4200` `UP (200)`.
- **Arquivos atualizados no Projeto / Cofre:**
  - [regras-negocio.md](../../contexto/regras-negocio.md) (`RN-004`, `RN-005`, `RN-009`, `RN-012` -> `ativa`)
  - [README.md](../../README.md)
  - [CHANGELOG.md](../../CHANGELOG.md)
  - [contratos-rest-control-plane.md](../../docs/contratos-rest-control-plane.md)
  - [apps/backend/README.md](../../apps/backend/README.md)
  - [apps/frontend/README.md](../../apps/frontend/README.md)
  - [estado-sessao.md](../../contexto/estado-sessao.md)
