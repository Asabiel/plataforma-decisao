---
id: US-020
epico: EP-006
titulo: "Manter suíte de testes de regressão (JSON/CSV e .scesim) como gate de publicação"
status: backlog
prioridade: alta
regras_negocio: [RN-004, RN-005, RN-006, RN-009, RN-012, RN-013, RN-014, RN-021]
adrs: [ADR-0001, ADR-0003]
atualizado_em: 2026-12-24
tags: [historia, testes-regressao, scesim, gate-publicacao, sandbox, ep-006]
---

# US-020 — Manter suíte de testes de regressão (JSON/CSV e .scesim) como gate de publicação

> **História Evolutiva em 4 Camadas:** história em `backlog/` com Camadas 1 e 2 refinadas; aguardando Camada 3 (BDD via `garantir-qualidade`) para cumprir o DoR. Consulte [quality-gates.md](../../../../vault/04-qualidade/quality-gates.md).

---

## Camada 1 — Visão de Negócio (`criar-historia-negocio`)

### 1.1 Contexto e Valor de Negócio
O Sandbox atual (`US-003` e `US-011`) permite testar um payload por vez, de forma efêmera. A cada alteração de regra, o analista precisa digitar novamente os mesmos casos críticos (cliente VIP, negativado, menor de idade, fallback) para garantir que nada quebrou.

Alinhado ao padrão **Test Scenarios (`.scesim`)** do **Apache KIE 10.x** e às suítes de regressão de **InRule** e **Taktile**, esta história cria um repositório persistido e versionado de cenários de teste por motor que atua como **gate automático obrigatório antes da publicação**.

### 1.2 Narrativa da História
- **Como** Analista de Regras de Negócio (`PER-01`) e Aprovador de Risco e Governança (`PER-04`)
- **Quero** salvar cenários de teste (entrada + saída esperada) por motor, importá-los em JSON/CSV ou `.scesim` (DMN), executá-los em lote contra o rascunho e exigir `100%` de aprovação antes de publicar
- **Para que** cada nova versão comprove objetivamente que não causou regressão nos casos críticos de negócio.

### 1.3 Regras de Negócio Vinculadas
*(Registradas em [regras-negocio.md](../../contexto/regras-negocio.md))*
- `RN-004`, `RN-005`, `RN-009`, `RN-012`: Semântica determinística de avaliação nativa.
- `RN-006`: Versões publicadas imutáveis; gate impede publicação não validada quando ativo.
- `RN-013`, `RN-014`: Segregação `NATIVE`/`APACHE_KIE_DMN` e proteção anti-XXE / `512 KB` na importação de `.scesim`.
- `RN-021` *(proposta)*: Suíte de cenários versionada; com `regressionGateEnabled = true`, publicação exige `100%` `PASSED` sobre o exato `draftVersion` e `targetChecksumSha256` a publicar.

### 1.4 Critérios de Aceite de Negócio
- `CA-01` **CRUD de cenários de teste:** Analista cria, edita, desativa e remove cenários (`name`, `description`, `input`, `expectedOutput`, `expectedMatched?` para nativo ou `expectedDecisionNames?` para DMN) e também pode promover uma simulação recém-executada no Sandbox com 1 clique (*"Salvar como cenário"*).
- `CA-02` **Importação e exportação:** Suporta importação/exportação em JSON e CSV para motores `NATIVE` e `APACHE_KIE_DMN` (teto de `500` cenários por importação / `2 MB`) e importação de arquivos `.scesim` (XML protegido contra XXE) exclusivamente para motores `APACHE_KIE_DMN`.
- `CA-03` **Execução em lote com relatório detalhado:** Executar a suíte contra `DRAFT` (ou versão `PUBLISHED`) retorna placar consolidado (`total`, `passed`, `failed`, `durationMs`) e diff por campo entre valor esperado e obtido em cada cenário falho.
- `CA-04` **Gate obrigatório vinculado ao checksum do rascunho:** Quando `regressionGateEnabled = true` no motor, `POST /publish` só prossegue se houver execução mais recente `PASSED` (`failed == 0`, `total >= 1`) com `targetChecksumSha256` idêntico ao do rascunho atual; qualquer edição posterior invalida automaticamente a execução anterior (`422 REGRESSION_GATE_FAILED`).
- `CA-05` **Não-interferência com produção:** Execuções da suíte são estritamente *read-only* no `control-plane` e não afetam contadores `executionsLastMinute` (`RN-017`) nem trilha produtiva (`RN-025`).

### 1.5 Escopo, Fora de Escopo e Dependências
- **Inclui:** CRUD e import/export (JSON/CSV + `.scesim` DMN), execução em lote contra `DRAFT`/`PUBLISHED`, histórico de execuções, política `regressionGateEnabled` por motor e UI dedicada no Portal.
- **Não inclui (fora de escopo desta fatia):** testes em lote contra milhões de registros históricos (cobertos no Backtesting `US-023`); geração automática de cenários por IA (coberta na `US-029`).
- **Dependências:** `US-003`, `US-004`, `US-011`, `US-012`.

---

## Camada 2 — Refinamento Técnico / Engenharia de Software (`refinar-historia-tecnica`)

### 2.1 Análise de Impacto Arquitetural
- **Decisão Arquitetural:** evolutiva sobre [ADR-0001](../../contexto/adrs/ADR-0001-arquitetura-multimodulo-control-execution-plane.md) e [ADR-0003](../../contexto/adrs/ADR-0003-motor-apache-kie-dmn.md) — **não requer nova ADR**. Reutiliza diretamente `RuleEvaluator` (`decision-core`) e `KieDmnSandboxService` (`control-plane`). Zero impacto nos runtimes isolados.
- **Backend (`control-plane` — novo pacote `com.plataformadecisao.controlplane.regression`):**
  - `domain/model/`: `TestScenario`, `TestScenarioAssertion`, `TestSuiteRun`, `TestScenarioRunResult`, `RegressionGatePolicy(boolean enabled)`.
  - `application/service/`: `TestScenarioManagementService`, `TestSuiteExecutionService` (executa comparação numérica exata `BigDecimal.compareTo` para campos numéricos e validação de subconjunto para `expectedOutput`), `ScesimImportService` (parser JAXP anti-XXE mapeando `factMappingValues` do formato `.scesim` KIE 10.x para cenários DMN).
  - Extensão em `RulePublicationService` e `KieDmnPublicationService`: valida existência de `TestSuiteRun` com `status == PASSED`, `totalScenarios >= 1`, `failedCount == 0` e `targetChecksumSha256 == currentDraftChecksum` quando `regressionGateEnabled == true`.
  - Extensão em `DecisionEngine` e `KieEngine`: campo `RegressionGatePolicy` (default `enabled = false`).
- **Frontend Angular (`apps/frontend/src/app/features/regression/`):**
  - Feature lazy reutilizada nas áreas `/engines/:engineKey/tests` e `/kie-engines/:engineKey/tests` (mantendo segregação `RN-013`), mais botão *"Salvar como cenário"* nos painéis de resultado do Sandbox nativo e DMN.

### 2.2 Contratos REST (OpenAPI)

| Método e Rota | Request DTO / Query | Response (`2xx`) | Erros (`ProblemDetail`) | Idempotência |
| :--- | :--- | :--- | :--- | :--- |
| `GET /api/v1/{base}/{engineKey}/scenarios` *(base: `engines` \| `kie-engines`)* | Query: `page`, `size`, `enabled?` | `200 OK` (`PagedResponse<TestScenarioResponse>`) | `404` | Sim (`GET`) |
| `POST /api/v1/{base}/{engineKey}/scenarios` | `{ name, description?, input, expectedOutput, expectedMatched?, enabled? }` | `201 Created` (`TestScenarioResponse`) | `400`, `404`, `409 DUPLICATE_SCENARIO_NAME`, `422 INVALID_EVALUATION_INPUT` | Não |
| `PUT /api/v1/{base}/{engineKey}/scenarios/{scenarioId}` | DTO atualizado + `version` | `200 OK` | `404`, `409 OPTIMISTIC_LOCK_CONFLICT`, `422` | Sim (otimista) |
| `DELETE /api/v1/{base}/{engineKey}/scenarios/{scenarioId}` | — | `204 No Content` | `404` | Sim (`DELETE`) |
| `POST /api/v1/{base}/{engineKey}/scenarios/import` | Multipart `file` (`JSON`, `CSV` ou `.scesim` apenas em `kie-engines`) | `200 OK` (`ImportScenariosResult`) | `400 SCENARIO_PAYLOAD_TOO_LARGE \| DMN_SECURITY_VIOLATION`, `422 INVALID_SCESIM_FORMAT` | Não |
| `GET /api/v1/{base}/{engineKey}/scenarios/export` | Query: `format=json\|csv` | `200 OK` (download) | `404` | Sim (`GET`) |
| `POST /api/v1/{base}/{engineKey}/scenarios/run` | `{ target: DRAFT \| PUBLISHED, versionNumber? }` | `200 OK` (`TestSuiteRunResponse`) | `404`, `422 NO_ENABLED_SCENARIOS` | Não |
| `GET /api/v1/{base}/{engineKey}/scenarios/runs` | Query: `page`, `size` | `200 OK` (`PagedResponse<TestSuiteRunSummaryResponse>`) | `404` | Sim (`GET`) |
| `POST /api/v1/{base}/{engineKey}/publish` | Inalterado | Inalterado | Novo `422 REGRESSION_GATE_FAILED` | Sim (`Idempotency-Key`) |

### 2.3 Mensageria Kafka (KRaft)
- **Tópicos:** nenhum novo tópico nem alteração nos eventos existentes (execução 100% *read-only* no `control-plane`).

### 2.4 Modelagem MongoDB (`plataforma_decisao_db`)
- **Coleção `test_scenarios`:**
  - Campos: `_id`, `engineType` (`NATIVE`|`APACHE_KIE_DMN`), `engineKey`, `name`, `description`, `input` (`Document`), `expectedOutput` (`Document`), `expectedMatched` (`Boolean`, nullable), `enabled` (`Boolean`), `sourceFormat` (`MANUAL`|`JSON`|`CSV`|`SCESIM`), `version` (`@Version`), `createdBy`, `createdAt`, `updatedAt`.
  - Índices: `{ engineType: 1, engineKey: 1, name: 1 }` (`unique: true`), `{ engineType: 1, engineKey: 1, enabled: 1 }`.
- **Coleção `test_scenario_runs`:**
  - Campos: `_id`, `engineType`, `engineKey`, `target` (`DRAFT`|`PUBLISHED`), `targetVersion` (`Integer`), `targetChecksumSha256` (`String`), `status` (`PASSED`|`FAILED`), `totalScenarios`, `passedCount`, `failedCount`, `durationMs`, `results[]` (limitado ao teto da suíte), `executedBy`, `executedAt`.
  - Índices: `{ engineType: 1, engineKey: 1, executedAt: -1 }`, `{ executedAt: 1 }` (**TTL `90` dias** configurável para retenção controlada).
- **Coleções `engines` / `kie_engines`:** subdocumento opcional `regressionGatePolicy: { enabled: Boolean }` (default `false`).

### 2.5 Impacto Frontend Angular 22+
- **Rotas lazy:** `/engines/:engineKey/tests` e `/kie-engines/:engineKey/tests`.
- **Componentes (`OnPush`, `Signals`):** `TestScenariosPageComponent`, `ScenarioFormDialogComponent`, `ScenarioImportDialogComponent` (habilitando `.scesim` somente em `APACHE_KIE_DMN`), `TestRunSummaryBarComponent` e `TestRunResultsTableComponent` (com diff esperado vs. obtido).
- **Integração com Sandbox e Publicação:** botão *"Salvar como cenário"* no Sandbox; badge no modal de publicação exibindo estado do gate (`Aprovado`, `Falhou`, `Desatualizado — rascunho alterado`).
- **Estados de UX:** `loading`, `empty`, `running`, `error` (`ProblemDetail`), acessibilidade `aria-live="polite"`.

### 2.6 Requisitos Não Funcionais (Segurança, Performance, Observabilidade)
- **Segurança:** parser `.scesim` usa o mesmo hardening anti-XXE da `RN-014`; teto de `2 MB` por importação, `500` cenários por execução e bloqueio de fórmulas CSV perigosas (*CSV Injection* com prefixo `'`, `=`, `+`, `-`, `@`) na exportação.
- **Performance:** execução síncrona de `500` cenários em memória `< 3s` (p95) usando snapshot DMN pré-compilado uma única vez por execução de suíte (reuso do `DMNRuntime` dentro da run).
- **Observabilidade:** metrics `plataforma_decisao_regression_runs_total` (tags `engineType`, `status`) e `plataforma_decisao_regression_duration_seconds`.

### 2.7 Decomposição em Tarefas Técnicas
- [ ] **Backend Domain/Application:** Criar pacote `regression` com CRUD, runner comparador `BigDecimal`, import/export JSON/CSV e `ScesimImportService`; integrar `regressionGatePolicy` em `publish`.
- [ ] **Backend Adapters (Web/Mongo):** Criar coleções `test_scenarios` e `test_scenario_runs` com índices e TTL `90d`; expor rotas REST `/scenarios*`; sanitizar exportação CSV; adicionar `422 REGRESSION_GATE_FAILED`.
- [ ] **Frontend Angular:** Criar feature `features/regression/`, rotas nativas e DMN, botão *"Salvar como cenário"* no Sandbox e indicador de gate no diálogo de publicação.
- [ ] **Testes Unitários / Mutação / Integração / E2E:** Unitários de comparação `BigDecimal`, parsing `.scesim` anti-XXE e invalidação por checksum; PITest `>= 80%`; Testcontainers validando gate `422` e aprovação após run verde; Vitest/StrykerJS `>= 75%`; Playwright E2E cobrindo import + run + gate de publicação.
- [ ] **Documentação / Sync:** Atualizar `contratos-rest-control-plane.md`, promover `RN-021` para `ativa` e atualizar `CHANGELOG.md`.

---

## Camada 3 — Qualidade e Casos de Teste BDD (`garantir-qualidade`)

> *A ser preenchida pela habilidade `garantir-qualidade` (Modo 1: BDD) antes de mover a história para `refinadas/`.*

---

## Camada 4 — Registro de Entrega e Sincronização (`escrever-documentacao`)

> *A ser preenchida ao concluir implementação, testes e validação local.*
