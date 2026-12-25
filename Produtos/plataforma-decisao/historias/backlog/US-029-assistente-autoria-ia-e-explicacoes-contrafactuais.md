---
id: US-029
epico: EP-009
titulo: "Oferecer assistente de autoria por IA (somente DRAFT) e análise contrafactual no Sandbox"
status: backlog
prioridade: media
regras_negocio: [RN-003, RN-004, RN-006, RN-012, RN-013, RN-014, RN-020, RN-021, RN-030]
adrs: [ADR-0001, ADR-0003, ADR-0011]
atualizado_em: 2026-12-24
tags: [historia, ia-generativa, assistente-autoria, contrafactual, explainability, sandbox, ep-009]
---

# US-029 — Oferecer assistente de autoria por IA (somente DRAFT) e análise contrafactual no Sandbox

> **História Evolutiva em 4 Camadas:** história em `backlog/` com Camadas 1 e 2 refinadas; aguardando Camada 3 (BDD via `garantir-qualidade`) para cumprir o DoR. Consulte [quality-gates.md](../../../../vault/04-qualidade/quality-gates.md).

---

## Camada 1 — Visão de Negócio (`criar-historia-negocio`)

### 1.1 Contexto e Valor de Negócio
Traduzir políticas escritas em linguagem natural (ex.: documentos de crédito, PDFs regulatórios) para tabelas de decisão, expressões FEEL/DMN e cenários de teste ainda exige esforço manual considerável. Além disso, analistas frequentemente querem entender no Sandbox *"qual a menor mudança no cadastro do cliente para que um pedido NEGADO se torne APROVADO?"* (**análise contrafactual**).

Inspirado nas capacidades de **Decision Intelligence** de **Trisotech** e **FICO**, esta história introduz um **assistente de autoria por IA sob guardrails rígidos** (nunca auto-publica, nunca recebe PII real, sempre passa pelos validadores determinísticos) e um **calculador contrafactual local e determinístico** no Sandbox.

### 1.2 Narrativa da História
- **Como** Analista de Regras de Negócio (`PER-01`) e Aprovador de Risco e Governança (`PER-04`)
- **Quero** gerar rascunhos de regras (`NATIVE` ou `DMN`) e cenários de teste a partir de texto em português (sempre validados antes de aplicar como `DRAFT`) e calcular explicações contrafactuais no Sandbox
- **Para que** eu reduza drasticamente o tempo de criação de regras e entenda com precisão as fronteiras de decisão sem comprometer segurança nem governança.

### 1.3 Regras de Negócio Vinculadas
*(Registradas em [regras-negocio.md](../../contexto/regras-negocio.md))*
- `RN-003`, `RN-004`, `RN-012`, `RN-014`: Toda saída gerada por IA é obrigatoriamente submetida aos validadores reais (contrato, `BigDecimal`, anti-XXE, `512 KB` e compilação `kie-dmn-core`).
- `RN-006`: IA nunca cria, altera nem publica versões `PUBLISHED`.
- `RN-013`: Geração respeita o tipo do motor (`NATIVE` → JSON de tabela; `APACHE_KIE_DMN` → `.dmn` XML).
- `RN-020`, `RN-021`: Sugestão de regras já exibe relatório de análise estática e cenários gerados podem ser importados diretamente na suíte `US-020`.
- `RN-030` *(proposta)*: Abstração plugável `LlmProviderPort`, zero envio de PII real ao provedor LLM, geração restrita a `DRAFT`/cenários, auditoria sanitizada e análise contrafactual determinística *read-only* com limites configuráveis.

### 1.4 Critérios de Aceite de Negócio
- `CA-01` **Geração de rascunho a partir de linguagem natural:** Dado um prompt em português e o contrato do motor (somente schema de campos/tipos, zero dados de clientes), o assistente gera uma proposta de regras (`NATIVE` ou `.dmn`), submete-a automaticamente aos validadores oficiais + análise estática (`US-019`) e exibe o diff antes de o analista clicar em *"Aplicar ao Rascunho"*.
- `CA-02` **Geração de cenários de teste (`US-020`):** Dado o rascunho atual do motor, o assistente sugere cenários cobrindo caminhos felizes, limites (*boundary values*) e fallback; cada cenário é validado contra o contrato antes de permitir importação seletiva para `test_scenarios`.
- `CA-03` **Guardrails estritos de IA:** Não existe endpoint nem botão para a IA publicar/aprovar versão; respostas inválidas do modelo são devolvidas com flag `valid = false` e lista exata de violações (sem sobrescrever o rascunho salvo); feature pode ser desligada via `APP_AI_ASSISTANT_ENABLED=false` (ou provedor `NOOP` em local).
- `CA-04` **Análise contrafactual determinística no Sandbox (sem LLM!):** Dado um `input` avaliado no Sandbox (`NATIVE` ou `APACHE_KIE_DMN`), o usuário escolhe `targetOutput` desejado (ex.: `decisao = "APROVADO"`), campos alteráveis (`mutableFields[]`) e limites (`min`/`max`/`step` ou valores discretos). O motor de busca local retorna a **alteração mínima viável** (ex.: `score: 580 → 650`) ou informa explicitamente que nenhuma alteração dentro dos limites muda o desfecho.
- `CA-05` **Auditoria sanitizada e privacidade:** Toda chamada ao provedor LLM registra `ai_authoring_audit` com `actorId`, `engineKey`, `taskType`, `promptSanitized` (sem tokens/PII detectada por regex de CPF/CNPJ/e-mail/telefone), `validationPassed`, `latencyMs` e `tokenCount`.

### 1.5 Escopo, Fora de Escopo e Dependências
- **Inclui:** `LlmProviderPort` (adaptador HTTP OpenAI-compatible/Vertex/Ollama configurável + `DisabledLlmAdapter`), sanitizador de PII no prompt, validação automática pós-geração, sugestão de cenários, análise contrafactual local e auditoria `ai_authoring_audit`.
- **Não inclui (fora de escopo desta fatia):** uso de LLM em tempo real dentro de `POST /api/v1/evaluate`; *fine-tuning* de modelos proprietários; upload de PDFs/OCR nesta primeira fatia.
- **Dependências:** `US-003`, `US-011`, `US-019` (análise estática) e `US-020` (importação de cenários).

---

## Camada 2 — Refinamento Técnico / Engenharia de Software (`refinar-historia-tecnica`)

### 2.1 Análise de Impacto Arquitetural
- **Decisão Arquitetural / Nova ADR:** **criar `ADR-0011-assistente-ia-guardrails-e-contrafactuais.md`** documentando a arquitetura `LlmProviderPort`, sanitização pré-envio, isolamento fora do Execution Plane (zero IA nos runtimes) e algoritmo determinístico local de busca contrafactual.
- **`decision-core` (`com.plataformadecisao.core.explainability`):**
  - `CounterfactualSolver`: busca determinística *bounded* (busca de vizinhos / *coordinate perturbation* + *binary search* em `BigDecimal` para campos `NUMBER`, flip em `BOOLEAN`, enumeração restrita em `STRING`/`LIST`), respeitando `MAX_ITERATIONS` (default `500`), `mutableFields` e `constraints`, retornando alterações ordenadas por menor distância normalizada (`L1`).
- **`control-plane` (novo pacote `com.plataformadecisao.controlplane.ai`):**
  - `domain/port/out/LlmProviderPort`: abstração neutra de provedor (sem acoplar SDK de vendor no domínio).
  - `adapter/out/llm/OpenAiCompatibleLlmAdapter` (base URL + chave via env var `APP_AI_API_KEY`, timeout `15s`) + `NoOpLlmProviderAdapter` (quando `APP_AI_ASSISTANT_ENABLED=false`).
  - `PromptPiiSanitizer`: redige padrões CPF/CNPJ/e-mail/cartão/telefone antes do envio e da persistência de auditoria.
  - Pipeline de validação determinística reaproveitando `RuleContractValidator`, `DecisionTableStaticAnalyzer`, `KieDmnCompilerAdapter` (anti-XXE / `512 KB`) e `InputPayloadValidator`.
  - `CounterfactualService`: suporta `NATIVE` (via `DecisionTableEvaluator`) e `APACHE_KIE_DMN` (via `KieDmnSandboxService` com `DMNRuntime` pré-compilado uma única vez por solicitação).
- **Frontend Angular (`apps/frontend/src/app/features/ai-assistant/`):** painel lateral nos editores (gerar regras/cenários com preview diff) e aba *"E se... (Contrafactual)"* no Sandbox nativo e DMN.

### 2.2 Contratos REST (OpenAPI)

| Método e Rota | Request DTO / Query | Response (`2xx`) | Erros (`ProblemDetail`) | Idempotência |
| :--- | :--- | :--- | :--- | :--- |
| `POST /api/v1/{base}/{engineKey}/ai/generate-draft` | `{ instruction, includeCurrentDraft? }` | `200 OK` (`AiDraftSuggestionResponse` com `proposedDefinition`, `valid`, `validationErrors[]`, `staticAnalysisReport`) | `400`, `404`, `422 PROMPT_TOO_LARGE`, `429 AI_RATE_LIMITED`, `503 AI_DISABLED \| AI_PROVIDER_UNAVAILABLE` | Não |
| `POST /api/v1/{base}/{engineKey}/ai/generate-scenarios` | `{ maxScenarios (1..20), target? }` | `200 OK` (`AiScenarioSuggestionResponse[]`) | `400`, `404`, `429`, `503` | Não |
| `POST /api/v1/{base}/{engineKey}/sandbox/counterfactual` | `{ target: DRAFT\|PUBLISHED, versionNumber?, input, desiredOutputField, desiredValue, mutableFields[], constraints, maxIterations? }` | `200 OK` (`CounterfactualResponse` com `found`, `originalOutput`, `counterfactualInput`, `changes[]`, `iterationsUsed`) | `400`, `404`, `422 INVALID_EVALUATION_INPUT \| INVALID_CONSTRAINTS` | Sim (read-only) |
| `GET /api/v1/ai/audit` *(ADMIN/APPROVER)* | Query: `engineKey?`, `actorId?`, `page`, `size` | `200 OK` (`PagedResponse<AiAuthoringAuditSummary>`) | `403` | Sim (`GET`) |

### 2.3 Mensageria Kafka (KRaft)
- **Tópicos:** nenhum novo tópico (funcionalidade exclusivamente no `control-plane`, zero impacto nos runtimes).

### 2.4 Modelagem MongoDB (`plataforma_decisao_db`)
- **Nova coleção `ai_authoring_audit`:**
  - Campos: `_id`, `actorId`, `engineType`, `engineKey`, `taskType` (`GENERATE_DRAFT`|`GENERATE_SCENARIOS`), `provider`, `modelName`, `promptSanitized`, `validationPassed`, `appliedByUser` (`Boolean`), `tokenInput`, `tokenOutput`, `latencyMs`, `correlationId`, `createdAt`.
  - Índices: `{ engineType: 1, engineKey: 1, createdAt: -1 }`, `{ actorId: 1, createdAt: -1 }`, `{ createdAt: 1 }` (**TTL `180` dias**).

### 2.5 Impacto Frontend Angular 22+
- **Rotas:** nenhuma nova rota (drawers/abas em `/engines/:engineKey/rules`, `/kie-engines/:engineKey/editor` e nos Sandboxes).
- **Componentes (`OnPush`, `Signals`):** `AiDraftAssistantDrawerComponent` (com aviso `"Sugestão gerada por IA — revise antes de aplicar como rascunho"` e diff visual reutilizando `VersionDiffViewerComponent`), `AiScenariosPickerDialogComponent` e `CounterfactualExplorerComponent` no Sandbox.
- **Estados de UX:** `disabled` (feature flag `false`), `generating`, `preview-ready`, `validation-errors`, `error` (`ProblemDetail`).

### 2.6 Requisitos Não Funcionais (Segurança, Performance, Observabilidade)
- **Segurança & LGPD:** `PromptPiiSanitizer` obrigatório; limite `4.000` caracteres por prompt; *rate limit* por usuário (ex.: `10 req/min`); chave LLM apenas via env var/Secret; saída LLM **jamais** é executada via `eval` nem salva sem validação determinística (e anti-XXE no DMN).
- **Performance:** timeout rígido `15s` no provedor LLM; análise contrafactual limitada a `maxIterations <= 1.000` e `< 2s` (p95) usando snapshot compilado uma única vez.
- **Observabilidade:** `plataforma_decisao_ai_requests_total` (`taskType`, `valid`, `status`), `plataforma_decisao_ai_tokens_total` e `plataforma_decisao_counterfactual_duration_seconds`.

### 2.7 Decomposição em Tarefas Técnicas
- [ ] **Backend Core:** Implementar `CounterfactualSolver` (busca binária `BigDecimal`, limites e distância `L1`) em `decision-core`.
- [ ] **Backend Control Plane:** Criar pacote `ai` com `LlmProviderPort`, `OpenAiCompatibleLlmAdapter`, `NoOpLlmProviderAdapter`, `PromptPiiSanitizer`, validação automática, `CounterfactualService`, rate limit e coleção `ai_authoring_audit`.
- [ ] **Frontend Angular:** Criar `features/ai-assistant/` (drawers nos editores + importador de cenários) e `CounterfactualExplorerComponent` no Sandbox.
- [ ] **Testes Unitários / Mutação / Integração / E2E:** Unitários de sanitização PII, busca contrafactual (`found=true`/`false`, `BigDecimal`) e rejeição de saída LLM com XXE/erro de contrato; WireMock simulando provedor LLM; PITest `>= 80%`; Vitest/StrykerJS `>= 75%`; Playwright E2E.
- [ ] **Documentação / ADR / Sync:** Criar `ADR-0011`, atualizar contratos REST, promover `RN-030` e atualizar `CHANGELOG.md`.

---

## Camada 3 — Qualidade e Casos de Teste BDD (`garantir-qualidade`)

> *A ser preenchida pela habilidade `garantir-qualidade` (Modo 1: BDD) antes de mover a história para `refinadas/`.*

---

## Camada 4 — Registro de Entrega e Sincronização (`escrever-documentacao`)

> *A ser preenchida ao concluir implementação, testes e validação local.*
