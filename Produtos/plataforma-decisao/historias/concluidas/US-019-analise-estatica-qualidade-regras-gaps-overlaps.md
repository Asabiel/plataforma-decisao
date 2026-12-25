---
id: US-019
epico: EP-006
titulo: "Executar análise estática de qualidade de regras (gaps, overlaps e redundâncias)"
status: concluida
prioridade: alta
regras_negocio: [RN-003, RN-004, RN-005, RN-006, RN-012, RN-013, RN-014, RN-020]
adrs: [ADR-0001, ADR-0003]
atualizado_em: 2026-12-24
tags: [historia, analise-estatica, gaps, overlaps, dmn, qualidade, ep-006]
---

# US-019 — Executar análise estática de qualidade de regras (gaps, overlaps e redundâncias)

> **História Evolutiva em 4 Camadas:** história em `backlog/` com Camadas 1 e 2 refinadas; aguardando Camada 3 (BDD via `garantir-qualidade`) para cumprir o DoR. Consulte [quality-gates.md](../../../../vault/04-qualidade/quality-gates.md).

---

## Camada 1 — Visão de Negócio (`criar-historia-negocio`)

### 1.1 Contexto e Valor de Negócio
Mesmo quando uma tabela de decisão ou modelo DMN é sintaticamente válido e compilável, erros lógicos silenciosos — como faixas de score descobertas (*gaps*), duas regras conflitantes para o mesmo perfil (*overlaps*), linhas jamais alcançáveis (*unreachable*) ou condições redundantes — chegam facilmente a produção e geram recusas indevidas ou aprovações inconsistentes.

Inspirado no analisador estático do **Apache KIE DMN** e em suítes como **IBM ADS**, esta história entrega uma verificação estática determinística sob demanda no editor e integrada como gate configurável na publicação.

### 1.2 Narrativa da História
- **Como** Analista de Regras de Negócio (`PER-01`) e Aprovador de Risco e Governança (`PER-04`)
- **Quero** executar análise estática no rascunho de um motor para identificar lacunas, sobreposições, regras inalcançáveis e redundâncias, com opção de bloquear publicação em achados críticos
- **Para que** eu corrija anomalias lógicas antes que cheguem ao ambiente produtivo.

### 1.3 Regras de Negócio Vinculadas
*(Registradas em [regras-negocio.md](../../contexto/regras-negocio.md))*
- `RN-003`, `RN-004`, `RN-005`, `RN-012`: Semântica `AND` intralinha, fallback único, `FIRST`/`PRIORITY` e comparação decimal exata `BigDecimal` usadas pelo analisador nativo.
- `RN-006`: Publicação permanece restrita a conjuntos válidos.
- `RN-013`, `RN-014`: Segregação `NATIVE` vs `APACHE_KIE_DMN` e proteção anti-XXE / `512 KB` na análise DMN.
- `RN-020` *(proposta)*: Classificação de achados em `ERROR`/`WARNING` para `GAP`, `OVERLAP`, `UNREACHABLE_RULE` e `REDUNDANT_CONDITION`, com bloqueio configurável (`blockOnErrors`) na publicação.

### 1.4 Critérios de Aceite de Negócio
- `CA-01` **Análise estática em tabelas nativas (`NATIVE`):** Detecta: (a) `GAP` em campos `BOOLEAN` e intervalos numéricos `NUMBER` (`<`, `<=`, `>`, `>=`, `=`) sem fallback; (b) `OVERLAP` entre duas linhas habilitadas com mesmo `priority` (ou sob `FIRST` com saídas divergentes); (c) `UNREACHABLE_RULE` (linha completamente sombreada por regra anterior de maior precedência); e (d) `REDUNDANT_CONDITION` / valores duplicados em `IN`.
- `CA-02` **Análise estática em modelos DMN (`APACHE_KIE_DMN`):** Invoca a verificação estática do ecossistema Apache KIE (`DMNAnalyser` / tabelas de decisão DMN) e mapeia os achados de `DECISION_TABLE_GAP`, `OVERLAP`, `SUBSUMPTION` e `MASKED_RULE` para o mesmo formato unificado de relatório.
- `CA-03` **Severidade e política configurável por motor:** Cada achado informa código, severidade (`ERROR` | `WARNING`), identificador da regra/decisão afetada, descrição clara em PT-BR e sugestão de correção. O motor expõe política `staticAnalysisPolicy` (`blockOnErrors: boolean`, default `false` para retrocompatibilidade).
- `CA-04` **Bloqueio automático na publicação:** Quando `blockOnErrors = true` e houver `>= 1` achado `ERROR` no rascunho atual, `POST /publish` é rejeitado com erro explicativo listando os achados; achados `WARNING` nunca bloqueiam.
- `CA-05` **Visualização integrada no editor:** Analista dispara *"Analisar regras"* diretamente nos editores nativo e DMN e navega com 1 clique do alerta até a linha/decisão correspondente.

### 1.5 Escopo, Fora de Escopo e Dependências
- **Inclui:** analisador estático `NATIVE` (`decision-core`), adaptador de análise estática `APACHE_KIE_DMN` (`kie-dmn-validation`), endpoints de análise, política `staticAnalysisPolicy` no cadastro do motor e painel de achados no Portal.
- **Não inclui (fora de escopo desta fatia):** auto-correção automática das regras; execução de cenários de teste (coberta na `US-020`); verificação formal de expressões FEEL arbitrárias com funções externas ou loops.
- **Dependências:** `US-002`, `US-004`, `US-010`, `US-012`.

---

## Camada 2 — Refinamento Técnico / Engenharia de Software (`refinar-historia-tecnica`)

### 2.1 Análise de Impacto Arquitetural
- **Decisão Arquitetural:** evolutiva sobre [ADR-0001](../../contexto/adrs/ADR-0001-arquitetura-multimodulo-control-execution-plane.md) e [ADR-0003](../../contexto/adrs/ADR-0003-motor-apache-kie-dmn.md) — **não requer nova ADR**. Execução ocorre exclusivamente no `control-plane` (e lógica pura no `decision-core`); **zero impacto nos runtimes isolados**.
- **Módulos e camadas impactados:**
  - **`decision-core` (`com.plataformadecisao.core.analysis`):**
    - Records puros: `RuleAnalysisFinding` (`findingType`, `severity`, `targetId`, `fieldName`, `message`, `suggestion`), `StaticAnalysisReport` (`engineType`, `draftVersion`, `analyzedAt`, `errorCount`, `warningCount`, `findings`, `limitedFields`).
    - Serviço puro `DecisionTableStaticAnalyzer`: projeção por intervalos `BigDecimal` (`(-∞, +∞)`, abertos/fechados), cobertura booleana (`true`/`false`), análise de subsunção por linha em ordem `FIRST`/`PRIORITY` com teto defensivo de combinações (`MAX_COMBINATIONS = 10_000`; quando ultrapassado, emite `WARNING ANALYSIS_TRUNCATED` sem travar CPU).
  - **`control-plane`:**
    - Novo pacote `com.plataformadecisao.controlplane.analysis`: `StaticAnalysisPort`, `AnalyzeDraftUseCase`, `StaticAnalysisService`, `KieDmnStaticAnalyzerAdapter` (encapsulando `org.kie.dmn.validation.dtanalysis.DMNDTAnalyser` sobre XML já validado anti-XXE / `<= 512 KB`).
    - Extensão de `DecisionEngine` e `KieEngine` com value object `StaticAnalysisPolicy(boolean blockOnErrors)` (default `false`).
    - Integração em `RulePublicationService` e `KieDmnPublicationService` antes da alocação de `versionNumber` (`$inc`).
  - **Frontend Angular (`apps/frontend/src/app/`):**
    - Componente reutilizável `shared/ui/static-analysis-panel/`, integração em `features/rules/pages/decision-table-editor/`, `features/kie-engines/pages/kie-dmn-editor/` e formulários de configuração de motor.

### 2.2 Contratos REST (OpenAPI)

| Método e Rota | Request DTO / Query | Response (`2xx`) | Erros (`ProblemDetail`) | Idempotência |
| :--- | :--- | :--- | :--- | :--- |
| `POST /api/v1/engines/{engineKey}/draft/analyze` | Corpo opcional `{ tableOverride? }` (default: analisa rascunho salvo) | `200 OK` (`StaticAnalysisReportResponse`) | `400`, `404 ENGINE_NOT_FOUND \| DRAFT_NOT_FOUND`, `422 INVALID_RULE_DEFINITION` | Sim (read-only) |
| `POST /api/v1/kie-engines/{engineKey}/draft/analyze` | Corpo opcional `{ dmnXmlOverride? }` (default: rascunho salvo) | `200 OK` (`StaticAnalysisReportResponse`) | `400 DMN_PAYLOAD_TOO_LARGE \| DMN_SECURITY_VIOLATION`, `404 KIE_ENGINE_NOT_FOUND \| KIE_DRAFT_NOT_FOUND`, `422 INVALID_DMN_MODEL` | Sim (read-only) |
| `PUT /api/v1/engines/{engineKey}` / `PUT /api/v1/kie-engines/{engineKey}` | Campo aditivo opcional `staticAnalysisPolicy: { blockOnErrors }` | `200 OK` | Inalterados | Sim (otimista) |
| `POST /api/v1/engines/{engineKey}/publish` e `/kie-engines/{engineKey}/publish` | Inalterado | Inalterado | Novo `422 STATIC_ANALYSIS_BLOCKED` com `errors[]` detalhando cada achado `ERROR` | Sim (`Idempotency-Key`) |

### 2.3 Mensageria Kafka (KRaft)
- **Tópicos:** nenhum novo tópico nem alteração de envelope Kafka (verificação ocorre antes da publicação no `control-plane`).

### 2.4 Modelagem MongoDB (`plataforma_decisao_db`)
- **Coleções impactadas:** `engines` e `kie_engines`.
- **Novo subdocumento opcional:** `staticAnalysisPolicy: { blockOnErrors: Boolean }` (leitura de documentos legados assume `false`).
- **Coleções `rule_snapshots` e `kie_snapshots`:** campo opcional `staticAnalysisSummary: { errorCount: Integer, warningCount: Integer, analyzedAt: Instant }` congelado no momento da publicação para rastreabilidade futura (inclusive na tela de aprovação `US-021`).
- **Índices:** nenhum novo índice necessário.

### 2.5 Impacto Frontend Angular 22+
- **Rotas:** nenhuma nova rota (painel embutido como aba/drawer lateral nos editores `/engines/:engineKey/rules` e `/kie-engines/:engineKey/editor`).
- **Componentes (`OnPush`, `Signals`):** `StaticAnalysisPanelComponent` com filtros por severidade (`Todos`, `Erros`, `Avisos`), resumo numérico, botão de foco na regra (`rowSelected` output) e estado vazio positivo (`"Nenhuma anomalia encontrada"`).
- **Configuração de motor:** toggle `"Bloquear publicação se houver erros na análise estática"` em criação/edição de motor nativo e DMN.
- **Estados de UX:** `idle`, `analyzing`, `ready`, `error` (`ProblemDetail`), anúncio `aria-live="polite"`.

### 2.6 Requisitos Não Funcionais (Segurança, Performance, Observabilidade)
- **Segurança:** toda análise de XML DMN aplica proteção anti-XXE e limite de `512 KB` (`RN-014`); nenhum dado de negócio/cliente é trafegado.
- **Performance:** timeout lógico de `3s` na análise estática e teto de combinações para evitar explosão combinatória em tabelas grandes (`> 100` linhas).
- **Observabilidade:** timer `plataforma_decisao_static_analysis_duration_seconds` (tag `engineType`) e counter `plataforma_decisao_static_analysis_findings_total` (tags `engineType`, `severity`, `findingType`).

### 2.7 Decomposição em Tarefas Técnicas
- [ ] **Backend Domain/Application:** Implementar `DecisionTableStaticAnalyzer` (intervalos `BigDecimal`, booleanos, subsunção) em `decision-core`; criar pacote `analysis` no `control-plane` com `KieDmnStaticAnalyzerAdapter` (`DMNDTAnalyser`); integrar `staticAnalysisPolicy` no cadastro e no `publish`.
- [ ] **Backend Adapters (Web/Mongo):** Adicionar `org.kie:kie-dmn-validation` (mesma versão `10.2.0` do BOM do projeto); expor `POST .../draft/analyze`; mapear `422 STATIC_ANALYSIS_BLOCKED`; persistir `staticAnalysisPolicy` e `staticAnalysisSummary`.
- [ ] **Frontend Angular:** Criar `StaticAnalysisPanelComponent`, botão `"Analisar regras"` nos editores nativo e DMN, navegação para a regra/decisão e toggle na tela de motor.
- [ ] **Testes Unitários / Mutação / Integração / E2E:** Testes unitários de fronteira numérica (`BigDecimal`), overlaps, regras sombreadas e truncamento; PITest `>= 80%`; Testcontainers validando bloqueio `422 STATIC_ANALYSIS_BLOCKED` na publicação; Vitest/StrykerJS `>= 75%`; Playwright E2E cobrindo detecção de gap e bloqueio/liberação de publicação.
- [ ] **Documentação / Sync:** Atualizar `contratos-rest-control-plane.md`, promover `RN-020` para `ativa` e atualizar `CHANGELOG.md`.

---

## Camada 3 — Qualidade e Casos de Teste BDD (`garantir-qualidade`)

### 3.1 Cenários BDD (Gherkin)
```gherkin
Funcionalidade: Análise estática de qualidade de regras (gaps, overlaps e redundâncias)

  Cenário: CT-01 - Detectar gap numérico e booleano em tabela nativa sem fallback
    Dado um rascunho nativo com regra "score >= 700" e outra "score < 600" sem linha fallback
    Quando o analista aciona POST /api/v1/engines/{engineKey}/draft/analyze
    Então o relatório retorna achado GAP de severidade ERROR indicando a faixa descoberta [600, 700)

  Cenário: CT-02 - Detectar overlap e regra inalcançável em tabela nativa
    Dado um rascunho com duas regras PRIORITY de mesma prioridade que se sobrepõem com saídas distintas e uma regra após fallback
    Quando a análise estática é executada
    Então o relatório sinaliza OVERLAP e UNREACHABLE_RULE com targetId e sugestão de correção

  Cenário: CT-03 - Análise estática em modelo DMN via Apache KIE
    Dado um rascunho DMN válido e protegido contra XXE com tabela de decisão contendo lacuna
    Quando o analista aciona POST /api/v1/kie-engines/{engineKey}/draft/analyze
    Então o adaptador DMNDTAnalyser mapeia os achados para o formato unificado StaticAnalysisReport

  Cenário: CT-04 - Bloqueio de publicação quando blockOnErrors=true
    Dado um motor com staticAnalysisPolicy.blockOnErrors=true e rascunho contendo achado ERROR
    Quando o analista tenta publicar via POST /publish
    Então a API retorna 422 Unprocessable Entity com código STATIC_ANALYSIS_BLOCKED listando os achados

  Cenário: CT-05 - Publicação liberada quando há apenas WARNING ou política desativada
    Dado um motor com blockOnErrors=false ou rascunho contendo apenas achados WARNING
    Quando o analista publica o rascunho
    Então a publicação conclui normalmente e registra staticAnalysisSummary no snapshot publicado

  Cenário: CT-06 - Proteção anti-XXE e limite de 512 KB na análise DMN
    Dado um XML DMN contendo declaração <!DOCTYPE>
    Quando a análise é solicitada via dmnXmlOverride
    Então a API retorna 400 Bad Request com código DMN_SECURITY_VIOLATION
```

### 3.2 Matriz de Rastreabilidade
| Regra (`RN`) | Critério (`CA`) | Caso BDD (`CT`) | Camada de Teste Automatizado |
| :--- | :--- | :--- | :--- |
| `RN-004`, `RN-005`, `RN-012`, `RN-020` | `CA-01` | `CT-01`, `CT-02` | Unitário (`DecisionTableStaticAnalyzerTest`) + PITest |
| `RN-013`, `RN-014`, `RN-020` | `CA-02` | `CT-03`, `CT-06` | Unitário (`KieDmnStaticAnalyzerAdapterTest`) + `@WebMvcTest` |
| `RN-006`, `RN-020` | `CA-03`, `CA-04`, `CA-05` | `CT-04`, `CT-05` | Testcontainers `Onda1GovernanceIT` + Playwright E2E |

### 3.3 Alvos de Qualidade e Mutação
- **PITest:** `core.analysis.*` e `controlplane.analysis.{domain,application}.*` `>= 80%`.
- **StrykerJS / Playwright:** `shared/ui/static-analysis-panel` `>= 75%` e jornada E2E análise + bloqueio.

---

## Camada 4 — Registro de Entrega e Sincronização (`escrever-documentacao`)

> *A ser preenchida ao concluir implementação, testes e validação local.*


---

## Camada 4 — Evidências de Implementação e Qualidade (DoD — `2026-12-24`)

- **Escopo entregue:** `DecisionTableStaticAnalyzer` (`decision-core`), `kie-dmn-validation:10.2.0` + `KieDmnStaticAnalyzerAdapter` (anti-XXE `RN-014` antes da análise), `StaticAnalysisService`, `StaticAnalysisController` (`POST .../draft/analyze`), `StaticAnalysisBlockedException` (`422 STATIC_ANALYSIS_BLOCKED`), `StaticAnalysisPolicy.blockOnErrors` nos formulários de motor e `StaticAnalysisPanelComponent` nos editores nativo e DMN.
- **Qualidade:** Pureza hexagonal `HEXAGONAL_PURITY_OK`; Maven `.\mvnw.cmd verify` **`426/426`** (incluindo `KieDmnStaticAnalyzerAdapterTest` real KIE 10.2.0 e `Onda1GovernanceIT` bloqueando publicação com `422 STATIC_ANALYSIS_BLOCKED`); PITest `decision-core` **`81%`** e `control-plane` **`82%`**; Vitest **`164/164`**; `ng build` Initial **`300.53 kB`**; Playwright E2E **`16/16`**.
- **RN promovida:** `RN-020` → `ativa`.
