---
id: US-011
epico: EP-003
titulo: "Implementar Sandbox DMN read-only na área exclusiva do Portal"
status: concluida
prioridade: alta
regras_negocio: [RN-006, RN-013, RN-014]
adrs: [ADR-0001, ADR-0002, ADR-0003]
atualizado_em: 2026-11-22
tags: [historia, apache-kie, dmn, sandbox, simulacao, feel, drd, ep-003]
---

# US-011 — Implementar Sandbox DMN read-only na área exclusiva do Portal

> **História Evolutiva em 4 Camadas:** Consulte [quality-gates.md](../../../../vault/04-qualidade/quality-gates.md) para validar DoR e DoD.

---

## Camada 1 — Visão de Negócio (`criar-historia-negocio`)

### 1.1 Contexto e Valor de Negócio
Modelos DMN frequentemente combinam várias decisões em grafo (**DRD**), tabelas com política `COLLECT SUM` e expressões **FEEL** sobre faixas e listas. Antes de publicar um rascunho `.dmn` para os containers isolados de produção, o Analista de Regras (`PER-01`) precisa simular cenários diretamente no **Sandbox DMN** do Portal, inspecionando não apenas a decisão final, mas também as **decisões intermediárias do DRD** e eventuais mensagens de erro FEEL.

A avaliação no Sandbox deve executar exatamente a mesma engine DMN (`kie-dmn-core`) que será usada em produção, garantindo paridade completa entre o teste no Portal e a execução distribuída.

### 1.2 Narrativa da História
- **Como** Analista de Regras de Negócio (`PER-01`)
- **Quero** simular payloads JSON contra o rascunho (`DRAFT`) ou versão publicada (`PUBLISHED`) de um motor DMN na área exclusiva do Portal
- **Para que** eu possa validar todas as decisões intermediárias e finais do diagrama antes de publicar, identificando falhas de expressão FEEL ou dados ausentes em ambiente seguro *read-only*.

### 1.3 Regras de Negócio Vinculadas
*(Todas registradas em [regras-negocio.md](../../contexto/regras-negocio.md))*
- `RN-006`: Suporte à distinção explícita entre simulação de rascunho (`DRAFT`) e versão publicada (`PUBLISHED`) sem alterar snapshots publicados.
- `RN-013`: Fluxo de simulação restrito à área exclusiva de motores `APACHE_KIE_DMN`.
- `RN-014`: Execução segura sobre modelo `.dmn` válido respeitando proteção anti-XXE, limite `<= 512 KB` e validação semântica/estrutural DMN antes da avaliação.

### 1.4 Critérios de Aceite de Negócio
- `CA-01` **Execução stateless e *read-only*:** A simulação no Sandbox avalia o modelo `.dmn` em memória sem modificar o rascunho salvo, sem criar publicações e sem emitir eventos para o broker.
- `CA-02` **Suporte a `DRAFT` e `PUBLISHED`:** Por padrão simula contra o rascunho (`DRAFT`), permitindo alternar para uma versão `PUBLISHED` específica assim que o versionamento estiver disponível (`US-012`), retornando erro controlado (`404`) quando o alvo não existir.
- `CA-03` **Visibilidade de decisões do DRD e alertas FEEL:** O retorno e o painel visual no Portal exibem claramente o resultado de cada nó de decisão avaliado no DRD (nome da decisão, status de avaliação, valor resultante), a saída consolidada, eventuais mensagens de diagnóstico/FEEL retornadas pelo motor e o tempo de avaliação em milissegundos.
- `CA-04` **Entrada flexível no Portal:** O usuário consegue preencher os dados de entrada a partir dos *Input Data* detectados no modelo DMN ou colar diretamente um JSON no editor de payload, com pré-validação de JSON inválido e aviso explícito de modo *read-only*.
- `CA-05` **Paridade determinística:** A lógica de execução do Sandbox DMN é compartilhada ou idêntica à do futuro runtime isolado KIE (`US-013`), preservando tipos numéricos, booleanos, datas/strings e listas no padrão FEEL/DMN.

### 1.5 Escopo, Fora de Escopo e Dependências
- **Inclui:**
  - Caso de uso e endpoint REST de simulação DMN *read-only* para `DRAFT` (e suporte preparado para `PUBLISHED`).
  - Tela e painel de resultado no Sandbox DMN dentro da área `/kie-engines/:engineKey/sandbox`, exibindo resultados por decisão do DRD e alertas FEEL.
- **Não inclui (fora de escopo desta fatia):**
  - Publicação imutável de versões `.dmn` (`US-012`) e execução em containers `kie-engine-runtime` (`US-013`).
- **Diretriz de Mitigação:** manter avaliação encapsulada sobre `kie-dmn-core` puro sem expor dependências KIE fora da camada de infraestrutura DMN e sem registrar dados sensíveis do payload de entrada em logs (LGPD).
- **Dependências:** `US-010` (`Editor Visual DMN e Rascunho .dmn`).

---

## Camada 2 — Refinamento Técnico / Engenharia de Software (`refinar-historia-tecnica`)

### 2.1 Análise de Impacto Arquitetural
- **Control Plane (`apps/backend/control-plane/` — Bounded Context `com.plataformadecisao.controlplane.kiedmn`):**
  - `domain/` (**100% Java 25 puro**, zero dependências Spring, KIE, Drools, Jackson, MongoDB, Jakarta Validation ou XML):
    - `model/KieSimulationTarget.java` (`DRAFT`, `PUBLISHED`)
    - `model/KieDmnSimulationCommand.java`, `KieDmnDecisionResult.java`, `KieDmnMessage.java`, `KieDmnEvaluationResult.java`, `KieDmnSimulationOutcome.java`, `PublishedKieDmnSnapshot.java`
    - `exception/KieDmnPublishedSnapshotNotFoundException.java` (`KIE_SNAPSHOT_NOT_FOUND`)
    - `port/in/SimulateKieDmnUseCase.java`
    - `port/out/KieDmnEvaluatorPort.java`, `port/out/KiePublishedSnapshotReaderPort.java`
  - `application/service/KieDmnSandboxSimulationService.java`: orquestra validação de `EngineKey`, existência de `KieEngine` em `kie_engines`, seleção do alvo (`DRAFT` em `kie_drafts` ou `PUBLISHED` via `KiePublishedSnapshotReaderPort`), chamada à porta `KieDmnEvaluatorPort` sem efeitos colaterais e log estruturado em conformidade com a LGPD.
  - `adapter/out/kie/`:
    - Reuso de `KieDmnModelValidatorAdapter` expondo `compileValidatedModel(String dmnXml)` (package-private com `CompiledKieDmn(DMNRuntime, DMNModel)`), preservando defesa anti-XXE (`RN-014`) sem duplicação de código.
    - `KieDmnEvaluatorAdapter` (`@Component` implementing `KieDmnEvaluatorPort`): normaliza valores numéricos para `BigDecimal`, executa `evaluateAll` ou `evaluateByName` (quando `decisionNames` não estiver vazio), mede duração em microssegundos, mapeia todas as decisões do DRD (`KieDmnDecisionResult`), `outputs` consolidado e mensagens FEEL/DMN (`KieDmnMessage`), convertendo tipos especiais/temporais FEEL para valores seguros serializáveis em Jackson 3.
  - `adapter/out/persistence/NoOpKiePublishedSnapshotReaderAdapter.java`: implementação padrão *no-op* retornando `Optional.empty()` até a entrega da `US-012` (quando será substituída por adapter `@Primary` lendo `kie_snapshots`).
  - `adapter/in/web/`: `KieDmnSandboxController`, `KieDmnSandboxWebMapper`, DTOs `record` (`SimulateKieDmnRequest`, `KieDmnDecisionResultResponse`, `KieDmnMessageResponse`, `SimulateKieDmnResponse`) e handler `@ExceptionHandler(KieDmnPublishedSnapshotNotFoundException.class)` no `GlobalExceptionHandler`.
- **Frontend Angular 22.3 (`apps/frontend/src/app/features/kie-engines/`):**
  - Rota *lazy-loaded* dedicada `/kie-engines/:engineKey/sandbox` mantendo o chunk inicial `< 310 kB`.
  - Novos módulos tipados (`kie-dmn-sandbox.model.ts`, `KieDmnSandboxApiService`, `KieDmnSandboxStore` com Signals, `KieDmnSimulationResultPanelComponent`, `KieDmnSandboxPageComponent`) integrados por CTAs no detalhe e no editor DMN.

### 2.2 Contratos REST (OpenAPI)
- **`POST /api/v1/kie-engines/{engineKey}/simulate`** — `200 OK` (`SimulateKieDmnResponse`)
  - **Request JSON (`SimulateKieDmnRequest`):**
    ```json
    {
      "target": "DRAFT",
      "versionNumber": null,
      "input": { "score": 780 },
      "decisionNames": []
    }
    ```
    - `target`: `"DRAFT"` (padrão quando omitido) ou `"PUBLISHED"`.
    - `versionNumber`: inteiro `> 0` opcional quando `target = "PUBLISHED"` (se omitido em `PUBLISHED`, usa a última versão publicada; rejeitado com `400 INVALID_KIE_ENGINE_METADATA` se `<= 0`).
    - `input`: objeto JSON obrigatório (`@NotNull`).
    - `decisionNames`: lista opcional de nomes de decisões a avaliar seletivamente no DRD (vazia/nula -> `evaluateAll`).
  - **Response JSON (`SimulateKieDmnResponse`):**
    `{ "engineKey", "target", "ruleVersion", "modelNamespace", "modelName", "hasErrors", "evaluationTimeMs", "outputs": {...}, "decisions": [{ "decisionId", "decisionName", "status", "result", "messages": [...] }], "messages": [{ "severity", "messageType", "sourceId", "text" }] }`
  - **Erros `ProblemDetail` (`application/problem+json`):**
    - `400 VALIDATION_ERROR`: JSON inválido ou `input` ausente/nulo.
    - `400 INVALID_KIE_ENGINE_METADATA`: `engineKey` fora de `kebab-case` ou `versionNumber <= 0` em `PUBLISHED`.
    - `400 DMN_PAYLOAD_TOO_LARGE` / `400 DMN_SECURITY_VIOLATION`: violação de teto/anti-XXE detectada antes da compilação (`RN-014`).
    - `404 KIE_ENGINE_NOT_FOUND`: motor DMN não cadastrado em `kie_engines`.
    - `404 KIE_DRAFT_NOT_FOUND`: simulação em `DRAFT` para motor sem rascunho salvo em `kie_drafts`.
    - `404 KIE_SNAPSHOT_NOT_FOUND`: simulação em `PUBLISHED` quando não houver versão publicada (ou versão informada inexistente).
    - `422 INVALID_DMN_MODEL`: XML inválido no alvo.

### 2.3 Mensageria Kafka (KRaft)
- Não aplicável: o Sandbox DMN é estritamente *stateless* e *read-only*, sem produção nem consumo de mensagens Kafka (`CA-01`).

### 2.4 Modelagem MongoDB
- Nenhuma nova coleção nem escrita em banco nesta história (`CA-01`): lê apenas as coleções segregadas existentes `kie_engines` (`US-009`) e `kie_drafts` (`US-010`), preservando `engines`, `rule_drafts` e `rule_snapshots` intactas.

### 2.5 Impacto Frontend Angular 22+
- **Rotas:** adicionar `{ path: ':engineKey/sandbox', loadComponent: ... KieDmnSandboxPageComponent }` em `kie-engines.routes.ts`.
- **Integração de Navegação:** adicionar link/botão **`Sandbox DMN`** em `KieEngineDetailPageComponent` e `KieDmnEditorPageComponent` mantendo segregação da área `/kie-engines` (`RN-013`).
- **Funcionalidades da Página (`KieDmnSandboxPageComponent`):**
  - Aviso visual explícito de execução **stateless e *read-only*** (`CA-01`, `CA-04`).
  - Seletor `Alvo da simulação` (`DRAFT` padrão ou `PUBLISHED` com input `versionNumber` e leitura opcional de `?target=PUBLISHED&version=N`).
  - Abas sincronizadas **Formulário (`inputData` extraídos do modelo)** <-> **Editor JSON** com detecção e bloqueio client-side de JSON sintaticamente inválido/não-objeto sem perder o texto digitado (`CA-04`).
  - Filtro opcional de decisões do DRD (`decisionNames`) por checkboxes alimentados por `draft.modelSummary.decisionNames`.
  - Painel `KieDmnSimulationResultPanelComponent` exibindo resumo (`target`, `ruleVersion`, `modelName`, `evaluationTimeMs`), **decisões do DRD** (`decisionName`, `status`, valor e mensagens locais), JSON consolidado de `outputs` e painel de **mensagens/diagnósticos FEEL**.

### 2.6 Requisitos Não Funcionais (Segurança, Performance, Observabilidade)
- **LGPD & Logs:** logs de simulação no backend registram exclusivamente `engineKey`, `target`, `ruleVersion`, `decisionsCount`, `hasErrors` e `evaluationTimeMs`, jamais imprimindo valores de `input` ou `outputs`.
- **Segurança XML (`RN-014`):** toda avaliação passa pela pipeline de segurança do `KieDmnModelValidatorAdapter` (bloqueio de DTD/`ENTITY` + parse seguro + teto `512 KB`).
- **Performance Frontend:** componente e dependências carregados em chunk *lazy* próprio (`kie-dmn-sandbox-page`), preservando chunk inicial `< 310 kB`.

### 2.7 Decomposição em Tarefas Técnicas
1. **Domínio & Aplicação `KieDmnSandbox` (`control-plane`):** criar modelos, `KieDmnPublishedSnapshotNotFoundException`, portas e `KieDmnSandboxSimulationService` 100% Java 25 puro.
2. **Adapters KIE, NoOp Reader & REST (`control-plane`):** expor `compileValidatedModel` em `KieDmnModelValidatorAdapter`, implementar `KieDmnEvaluatorAdapter`, `NoOpKiePublishedSnapshotReaderAdapter`, `KieDmnSandboxController`, `KieDmnSandboxWebMapper`, DTOs `record`, `KieEngineBeanConfig` e `GlobalExceptionHandler`.
3. **Qualidade & Testes Backend:** criar `KieDmnSandboxSimulationServiceTest`, `KieDmnEvaluatorAdapterTest`, `KieDmnSandboxControllerTest` (`@WebMvcTest`) e `KieDmnSandboxControlPlaneIT` (`Testcontainers mongo:8`), auditar pureza hexagonal (`0` imports proibidos), rodar `.\mvnw.cmd verify` e PITest (`>= 80%`).
4. **Frontend Sandbox DMN (`features/kie-engines/`):** implementar modelos, `KieDmnSandboxApiService`, `KieDmnSandboxStore`, `KieDmnSimulationResultPanelComponent`, `KieDmnSandboxPageComponent`, rota `:engineKey/sandbox`, links no detalhe/editor, testes Vitest, StrykerJS (`>= 75%`), mock stateful e `e2e/kie-dmn-sandbox.spec.ts` no Playwright.
5. **Documentação & DoD:** atualizar `EP-003`, `contratos-rest-control-plane.md`, `README.md`, `apps/{backend,frontend}/README.md`, `CHANGELOG.md`, `estado-sessao.md` e mover para `historias/concluidas/`.

---

## Camada 3 — Qualidade e Casos de Teste BDD (`garantir-qualidade`)

### 3.1 Cenários BDD (Gherkin)

```gherkin
Funcionalidade: Sandbox DMN read-only na área exclusiva DMN (APACHE_KIE_DMN)

  Cenário: CT-01 — Simular rascunho DMN multi-decisão (DRD + COLLECT SUM / FEEL) sem efeitos colaterais
    Dado que existe o motor DMN "credito-dmn" com rascunho ativo contendo decisões encadeadas (DRD) e expressão FEEL / COLLECT SUM
    Quando envio POST /api/v1/kie-engines/credito-dmn/simulate com target "DRAFT" e payload de entrada válido
    Então a API retorna HTTP 200 OK com modelName, evaluationTimeMs, outputs consolidados e lista completa de decisões do DRD com status e resultados
    E nenhum dado em kie_drafts é alterado nem há disparo de evento Kafka

  Cenário: CT-02 — Seleção parcial de decisões do DRD via decisionNames
    Dado que um rascunho DMN define as decisões "PontuacaoBase" e "DecisaoFinal"
    Quando simulo informando decisionNames ["PontuacaoBase"]
    Então apenas a decisão solicitada é retornada avaliada na lista decisions e em outputs

  Cenário: CT-03 — Tratar erro semântico/ausência em expressão FEEL durante simulação via diagnósticos estruturados
    Dado que um rascunho DMN válido referencia dado ausente ou gera alerta/erro de avaliação FEEL para certa entrada
    Quando simulo com esse payload de entrada
    Então o backend retorna HTTP 200 OK com hasErrors verdadeiro ou diagnóstico estruturado em messages (severity, sourceId, text)
    E o painel do Portal destaca claramente os alertas FEEL sem travar a interface

  Cenário: CT-04 — Bloquear simulação quando motor DMN ou rascunho não existir (404)
    Dado que o motor "ausente-dmn" não existe ou "sem-rascunho-dmn" não possui rascunho em kie_drafts
    Quando envio POST /api/v1/kie-engines/{engineKey}/simulate com target "DRAFT"
    Então a API retorna HTTP 404 Not Found com código KIE_ENGINE_NOT_FOUND ou KIE_DRAFT_NOT_FOUND em ProblemDetail

  Cenário: CT-05 — Tratar alvo PUBLISHED sem versão publicada (404 KIE_SNAPSHOT_NOT_FOUND) e validar versionNumber
    Dado que o motor DMN ainda não possui snapshots publicados
    Quando simulo selecionando target "PUBLISHED"
    Então a API retorna HTTP 404 Not Found com código KIE_SNAPSHOT_NOT_FOUND
    E ao enviar versionNumber <= 0 para PUBLISHED a API retorna HTTP 400 com código INVALID_KIE_ENGINE_METADATA

  Cenário: CT-06 — Validar entrada flexível (Formulário <-> Editor JSON) e bloquear JSON inválido no Portal
    Dado que estou em /kie-engines/credito-dmn/sandbox com aviso explícito de modo read-only
    Quando preencho o campo no Formulário dinâmico e alterno para a aba Editor JSON
    Então o JSON exibe exatamente os valores digitados
    Quando informo JSON inválido no editor e tento executar a simulação
    Então o Portal bloqueia a chamada REST com alerta de erro mantendo o texto digitado intacto para correção

  Cenário: CT-07 — Preservar proteção anti-XXE / 512 KB mesmo contra rascunho malicioso no repositório
    Dado que o fluxo de simulação invoca o avaliador DMN com payload XML contendo DTD/XXE ou tamanho > 512 KB
    Então a avaliação é abortada antes da compilação com KieDmnSecurityViolationException / KieDmnPayloadTooLargeException (HTTP 400)

  Cenário: CT-08 — Segregação operacional (RN-013) e proteção de dados em logs (LGPD)
    Dado que simulo o motor "credito-dmn" no Sandbox DMN
    Então nenhuma coleção ou rota nativa (/api/v1/engines) é acionada
    E os logs estruturados não contêm valores literais do payload input nem das saídas avaliadas
```

### 3.2 Matriz de Rastreabilidade
| Critério de Aceite | Regra de Negócio | Casos de Teste (`CT`) |
| :---: | :---: | :---: |
| `CA-01` Execução *stateless* e *read-only* | `RN-013` | `CT-01`, `CT-06`, `CT-08` |
| `CA-02` Suporte a `DRAFT` e `PUBLISHED` (`404` controlado) | `RN-006`, `RN-013` | `CT-01`, `CT-04`, `CT-05` |
| `CA-03` Visibilidade de nós DRD e diagnósticos FEEL | `RN-013`, `RN-014` | `CT-01`, `CT-02`, `CT-03` |
| `CA-04` Entrada Formulário/JSON, validação JSON e aviso *read-only* | `RN-013` | `CT-06` |
| `CA-05` Paridade determinística (`kie-dmn-core`), XXE e LGPD | `RN-014` | `CT-01`, `CT-05`, `CT-07`, `CT-08` |

### 3.3 Alvos de Qualidade e Mutação
- **Backend Java 25 (`control-plane`):** cobertura de linha e **mutation score >= 80%** no PITest incluindo os novos pacotes `kiedmn.{domain,application}`, além de pureza hexagonal (`0` imports proibidos).
- **Frontend Angular 22.3 (`features/kie-engines/`):** **mutation score >= 75%** no StrykerJS nos novos artefatos da `US-011`, `ChangeDetectionStrategy.OnPush` em 100% dos componentes, `0` diretivas legadas, bundle inicial `< 310 kB` e aprovação completa da suíte Playwright E2E (`13/13`).

---

## Camada 4 — Registro de Entrega e Sincronização (`escrever-documentacao`)

### 4.1 Checklist Definition of Done (DoD)
- [x] Sandbox DMN backend e frontend implementados segundo padrões do Cofre
- [x] Testes unitários verdes, mutação (PITest/Stryker) nos alvos e testes de integração/E2E verdes
- [x] Documentação do projeto e contratos REST sincronizados

### 4.2 Evidências e Documentos Atualizados
- **Comandos executados / Scores:**
  - **Backend — Reactor Completo (`.\mvnw.cmd verify` com Testcontainers `mongo:8` e `kafka:4.2.2`):** **`290/290` testes passando** (`47` em `decision-core` + `184` Surefire/`@WebMvcTest` em `control-plane` + `18` Failsafe ITs em `control-plane` incluindo `KieDmnSandboxControlPlaneIT` + `40` Surefire em `engine-runtime` + `1` `EngineRuntimeIT`), `0` falhas, `0` erros, `0` skips (`01:25 min`).
  - **Backend — Pureza Hexagonal & PITest:** `0` imports proibidos em `kiedmn/{domain,application}`; `.\mvnw.cmd -pl control-plane test-compile org.pitest:pitest-maven:mutationCoverage` com **`86%` (`406/470`)** *mutation score*, Line Coverage **`1072/1082 (99%)`**, *test strength* **`87%`** (`5` mutantes sem cobertura).
  - **Frontend — Unitários, Build & Compliance Angular 22.3:** `npm.cmd test` com **`54/54` arquivos (`134/134` testes Vitest passando)**; `npm.cmd run build` com chunk inicial **`295.05 kB`** (`main` `290.99 kB` / `79.97 kB` transfer) e chunk *lazy-loaded* `kie-dmn-sandbox-page` **`23.69 kB`** (`6.69 kB` transfer); **`8/8` componentes `OnPush`** em `features/kie-engines/` e **`0` diretivas legadas**.
  - **Frontend — Mutação (StrykerJS) & E2E (Playwright Chromium):** **`78,26%`** nos `5` arquivos da `US-011` (`392` mutantes: `234` mortos, `61` sobreviventes, `4` sem cobertura — `kie-dmn-sandbox-api.service.ts` `100,00%`, `kie-dmn-sandbox.store.ts` `92,31%`, `kie-dmn-sandbox.model.ts` `79,21%`, `kie-dmn-sandbox.page.ts` `69,39%`, `kie-dmn-simulation-result-panel.component.ts` `60,00%`); `npx.cmd playwright test` **`13/13` passando (`29.0s`)** em Chromium usando mock *stateful* (incluindo `e2e/kie-dmn-sandbox.spec.ts` em `830ms`).
- **Arquivos atualizados no Projeto / Cofre:** [EP-003](../../contexto/epicos/EP-003-motor-decisao-apache-kie-dmn.md), [README.md](../../README.md), [contratos-rest-control-plane.md](../../docs/contratos-rest-control-plane.md), [apps/backend/README.md](../../apps/backend/README.md), [apps/frontend/README.md](../../apps/frontend/README.md), [CHANGELOG.md](../../CHANGELOG.md) e [estado-sessao.md](../../contexto/estado-sessao.md).
