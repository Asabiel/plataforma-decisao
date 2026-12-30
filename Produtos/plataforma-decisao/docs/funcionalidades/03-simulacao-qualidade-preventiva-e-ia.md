---
tipo: documentacao-capacidade
camada: docs-produto
projeto: plataforma-decisao
status: ativo
atualizado_em: 2026-12-30
epicos: [EP-001, EP-003, EP-006, EP-007, EP-009]
historias: [US-003, US-011, US-019, US-020, US-023, US-029]
regras_negocio: [RN-003, RN-004, RN-005, RN-006, RN-009, RN-012, RN-014, RN-020, RN-021, RN-024, RN-030]
adrs: [ADR-0001, ADR-0002, ADR-0003, ADR-0011]
tags: [funcionalidades, sandbox, contrafactual, ia, analise-estatica, regressao, backtesting, what-if]
---

# 3. Simulação, Qualidade Preventiva e Inteligência de Autoria

---

## 1. Visão Geral e Escopo da Capacidade

Reúne todas as ferramentas **pré-publicação** que garantem que alterações de regras (`NATIVE` e `APACHE_KIE_DMN`) sejam testadas, explicadas, validadas matematicamente e comparadas contra dados históricos antes de impactar produção.

- **Personas atendidas:** Analista de Regras de Negócio (`PER-01`), QA / Validador de Políticas e Aprovadores (`PER-03`).
- **Isolamento estrito:** nenhuma das funcionalidades desta capacidade roda nos containers de produção (`engine-runtime` / `kie-engine-runtime`) nem altera métricas operacionais (`executionsLastMinute`, auditoria ou *analytics* produtivo).

---

## 2. O que é Possível Fazer com esta Funcionalidade

Na prática, esta capacidade permite que analistas de negócio, QA e aprovadores conduzam todo o ciclo de validação e descoberta **antes de qualquer mudança chegar à produção**:

- **Gerar rascunhos e baterias iniciais de teste a partir de linguagem natural (Assistente de IA em `DRAFT`):** transformar descrições de políticas em português em Tabelas de Decisão, modelos XML DMN ou cenários de regressão pré-validados deterministicamente, com redação automática de PII (CPF, CNPJ, e-mail e telefone) e revisão humana obrigatória antes de salvar.
- **Simular e depurar decisões individuais sem tocar na produção (Sandbox Nativo e DMN):** testar entradas via formulário dinâmico ou JSON contra o rascunho atual (`DRAFT`) ou qualquer versão histórica (`PUBLISHED`), inspecionando exatamente qual regra/condição casou ou falhou, se houve *fallback* / `defaultOutput`, e quais resultados e diagnósticos FEEL cada nó intermediário de um DRD produziu.
- **Descobrir a menor mudança que altera um resultado (Análise Contrafactual *"E se?"*):** escolher 1 ou 2 campos ajustáveis no Sandbox (ex.: renda, score, prazo ou valor solicitado) para calcular de forma 100% determinística — sem depender de LLM — o ajuste mínimo necessário para converter o desfecho da decisão (ou comprovar que nenhuma combinação dentro dos limites altera o resultado).
- **Encontrar falhas lógicas antes que virem incidentes (Análise Estática):** identificar automaticamente faixas descobertas (*gaps*), regras conflitantes (*overlaps*), linhas inalcançáveis sombreadas por regras anteriores e condições redundantes, podendo ativar o bloqueio automático de publicação (`blockOnErrors = true`) enquanto houver erros estruturais.
- **Travar regressões em políticas críticas (Suíte de Regressão como Gate):** cadastrar ou importar até `500` casos esperados (`.json`, `.csv` e `.scesim` para DMN), executar a bateria completa a cada edição e exigir `100%` de aprovação sobre o checksum exato do rascunho (`regressionGatePolicy.enabled = true`) para liberar a publicação.
- **Medir o impacto de negócio em lote antes da virada (*Backtesting / What-If*):** comparar uma versão candidata contra a versão publicada ativa sobre até `50.000` registros (`CSV`/`JSON` até `20 MB` ou amostras reais mascaradas `AUDIT_SAMPLE` da auditoria), analisando a matriz de migração de decisões (*de → para*), filtrando divergências específicas e exportando relatórios (`JSON`/`CSV`) para respaldar aprovações 4-olhos e comitês de risco.
- **Encadear um fluxo preventivo completo pré-publicação:** `1. Rascunhar (manual ou via IA) → 2. Auditar lógica (Análise Estática) → 3. Explorar casos de borda (Sandbox + Contrafactual) → 4. Garantir contratos de negócio (Suíte de Regressão) → 5. Quantificar impacto em massa (Backtesting What-If) → 6. Publicar ou enviar para aprovação 4-olhos`.

---

## 3. Fluxo Arquitetural

```mermaid
flowchart LR
    UI["Portal Angular<br/>(Sandbox · Regressão · Backtest · IA)"] -->|"REST /api/v1/*"| CP["Control Plane<br/>(sandbox · analysis · regression · backtest · ai)"]
    CP -->|"Avaliação read-only ·<br/>CounterfactualSolver · Analyzer"| Core["decision-core<br/>(Zero LLM · Determinístico)"]
    CP -->|"Prompt sanitizado (PII redigida)<br/>app.ai.enabled=true"| LLM["Provedor LLM Externo<br/>(Opcional — somente DRAFT)"]
    CP -->|"test_scenarios · test_scenario_runs<br/>backtest_jobs/results · ai_authoring_audit"| DB[("MongoDB 8<br/>(plataforma_decisao_db)")]
    CP -.->|"Amostras mascaradas<br/>(AUDIT_SAMPLE)"| Audit[("decision_audit_logs<br/>(LGPD)")]
```

---

## 4. Detalhamento das Funcionalidades

### 4.1 Sandbox Read-Only Nativo e DMN (`US-003`, `US-011`)

Ambiente seguro de simulação *stateless* para validar comportamento de uma versão específica sem publicá-la nem afetar instâncias em execução.

- **Alvo configurável:** suporta simulação contra **`DRAFT`** (padrão) ou qualquer versão **`PUBLISHED`** (`versionNumber` opcional).
- **Zero-drift com produção:** motores nativos executam `DecisionTableEvaluator` (`decision-core`); motores DMN compilam e avaliam via `kie-dmn-core:10.2.0` (`KieDmnEvaluatorAdapter`), incluindo filtro opcional por `decisionNames[]`.
- **Rastro completo:**
  - **Nativo:** saída calculada, `matched`, `fallbackApplied`, `appliedRuleId`, `evaluationTimeMs` e estado de cada regra/condição avaliada (incluindo `SKIPPED_DISABLED`).
  - **DMN:** saídas por nó do DRD, status individual (`SUCCEEDED`/`FAILED`) e mensagens de diagnóstico FEEL.
- **UX no Portal:** aviso explícito *read-only*, alternância sincronizada **Formulário Dinâmico ↔ Editor JSON** com validação sintática client-side, suporte a deep-link `?target=PUBLISHED&version=N` e anúncios acessíveis (`aria-live="polite"`).
- **Conformidade LGPD:** registra apenas metadados de execução (*meta-only*) nos logs, nunca gravando `input`/`output`.

### 4.2 Análise Contrafactual Determinística (`US-029`, `ADR-0011`, `RN-030`)

Responde à pergunta de negócio ***"Qual é a menor mudança nos dados de entrada que faria esta decisão mudar?"*** de forma 100% reproduzível e sem IA generativa.

- **Engine `CounterfactualSolver` (`decision-core`):** executa busca *read-only* sobre `DRAFT` ou `PUBLISHED` (compilando o modelo DMN uma única vez por requisição).
- **Estratégia de busca:**
  - **`NUMBER` (`BigDecimal`):** busca binária / grade respeitando faixas e precisão decimal.
  - **`BOOLEAN`:** inversão direta.
  - **`STRING` / `LIST`:** enumeração de candidatos permitidos.
- **Limites e otimização:** opera sobre **1 ou 2 campos mutáveis** escolhidos pelo usuário, minimizando distância L1 normalizada com teto rígido de **`1.000` iterações**. Retorna a alteração mínima viável ou informa explicitamente que nenhum ajuste dentro dos limites altera a decisão.

### 4.3 Assistente de Autoria por IA Restrito a `DRAFT` (`US-029`, `ADR-0011`, `RN-030`)

Acelera a tradução de políticas em linguagem natural para rascunhos estruturados e cenários de teste, mantendo controle humano absoluto.

- **Isolamento total:** existe exclusivamente no `control-plane` (`ai/`); **nenhuma dependência LLM** está presente em `engine-runtime`, `kie-engine-runtime` ou `decision-gateway`.
- **Modos de provedor (`LlmProviderPort`):**
  - `app.ai.enabled=false` (padrão seguro): utiliza `NoOpLlmProviderAdapter` e retorna `503 AI_PROVIDER_DISABLED`.
  - `app.ai.enabled=true`: utiliza `OpenAiCompatibleLlmAdapter` com chave obtida via variável de ambiente configurada em `APP_AI_API_KEY_ENV_VAR` (`AI_PROVIDER_API_KEY`).
- **Guardrails obrigatórios:**
  1. **Nunca publica:** gera apenas sugestões de `DRAFT` (`/ai/generate-draft`) ou cenários de regressão (`/ai/generate-scenarios`) sem gravar nem aprovar automaticamente.
  2. **Sanitização PII pré-envio (`PromptPiiSanitizer`):** mascara CPF, CNPJ, e-mail e telefone para `[REDACTED_<TIPO>]` antes de enviar ao provedor LLM e antes de persistir na auditoria.
  3. **Validação determinística obrigatória:** toda sugestão é submetida aos validadores reais (`RuleContractValidator`, `DecisionTableStaticAnalyzer` ou `DmnModelValidatorPort` anti-XXE) antes de ser exibida ao analista.
  4. **Rate limiting:** `SimpleRateLimiter` por `(tenantId, actorId)` (`APP_AI_RATE_LIMIT_PER_MINUTE=10`, retornando `429 AI_RATE_LIMIT_EXCEEDED`).
  5. **Auditoria sanitizada:** coleção `ai_authoring_audit` guarda prompt sanitizado truncado em `240` chars, hash SHA-256, `redactedPiiCount`, `validationPassed`, latência e ator, com **TTL `180` dias**.

### 4.4 Análise Estática de Qualidade de Regras (`US-019`, `RN-020`)

Audita matematicamente a consistência lógica do rascunho antes da publicação (`POST .../draft/analyze`), aceitando inclusive *override* do rascunho ainda não salvo.

- **Achados detectados:**
  - **`GAP`:** lacuna de cobertura para combinações válidas de entrada.
  - **`OVERLAP`:** sobreposição entre regras concorrentes.
  - **`UNREACHABLE_RULE`:** regra nunca alcançada por estar integralmente sombreada por outra anterior.
  - **`REDUNDANT_CONDITION`:** condição que não altera o resultado da linha.
  - **`ANALYSIS_TRUNCATED`:** sinaliza quando o espaço combinatório atinge o limite seguro de análise.
- **Gate de publicação:** severidades `ERROR` e `WARNING`. Quando `staticAnalysisPolicy.blockOnErrors = true`, qualquer `ERROR` impede a publicação com **`422 STATIC_ANALYSIS_BLOCKED`**.

### 4.5 Suíte de Testes de Regressão como Gate (`US-020`, `RN-021`)

Mantém casos de teste automatizados versionados por motor para evitar regressões silenciosas em políticas críticas.

- **CRUD e formatos:** gestão via `/scenarios` (`@Version` otimista) com importação `multipart/form-data` (limite padrão `2 MB`, até `500` cenários) nos formatos **`.json`**, **`.csv`** e **`.scesim`** (com validação anti-XXE em motores `APACHE_KIE_DMN`), além de exportação em JSON/CSV.
- **Execução e histórico:** `POST .../scenarios/run` avalia todos os cenários habilitados contra `DRAFT` ou `PUBLISHED`, reportando `PASSED`/`FAILED` e divergência exata por campo; resultados gravados em `test_scenario_runs` (TTL `90` dias).
- **Gate de publicação (`regressionGatePolicy.enabled = true`):** exige **`100%` dos cenários `PASSED`** sobre o exato `draftVersion` e checksum atual. Qualquer edição posterior no rascunho invalida a execução anterior e bloqueia a publicação com **`422 REGRESSION_GATE_FAILED`**.

### 4.6 Backtesting e Simulação em Lote (*What-If*) (`US-023`, `RN-024`)

Executa simulações em larga escala comparando **1 versão candidata** (`DRAFT` ou `PUBLISHED`) contra **1 versão de referência** (`PUBLISHED`), medindo impacto de negócio antes da virada.

- **Fontes de entrada:** upload de arquivo `CSV`/`JSON` (`<= 20 MB` e até **`50.000` linhas**) ou amostras reais já mascaradas da trilha de auditoria (`AUDIT_SAMPLE` via `AuditQueryService`).
- **Processamento assíncrono controlado:** `POST .../backtests` responde `202 Accepted` e enfileira até `APP_BACKTEST_MAX_CONCURRENT_JOBS=2` jobs paralelos com staging em `${java.io.tmpdir}/plataforma-decisao-backtests` e suporte a cancelamento cooperativo (`/cancel`).
- **Resultados e exportação:**
  - `impactSummary` (totais alterados, inalterados, erros e delta percentual) e **`transitionMatrix`** (de → para entre decisões).
  - Divergências paginadas com filtros `fromValue`/`toValue`.
  - Exportação agregada JSON/CSV (`/report`) com proteção contra ***CSV Injection*** (sanitização de células iniciadas por caracteres de fórmula).
  - Retenção automática via TTL **`30` dias** (`backtest_jobs` e `backtest_results`).

---

## 5. Referência Técnica Consolidada

### 5.1 Endpoints REST (`control-plane :8080`, `base = engines | kie-engines`)

| Método | Rota | Descrição |
| :--- | :--- | :--- |
| `POST` | `/api/v1/{base}/{engineKey}/simulate` | Simulação *read-only* (`DRAFT` / `PUBLISHED`) |
| `POST` | `/api/v1/{base}/{engineKey}/sandbox/counterfactual` | Solver contrafactual determinístico (`<= 1.000` iterações) |
| `POST` | `/api/v1/{base}/{engineKey}/ai/generate-draft` | Sugestão IA de rascunho (sanitizada + validada) |
| `POST` | `/api/v1/{base}/{engineKey}/ai/generate-scenarios` | Sugestão IA de cenários de teste |
| `GET` | `/api/v1/ai/audit?engineKey&page&size` | Trilha sanitizada de autoria IA (`TTL 180d`) |
| `POST` | `/api/v1/{base}/{engineKey}/draft/analyze` | Análise estática (`GAP`, `OVERLAP`, `UNREACHABLE_RULE`, `REDUNDANT_CONDITION`) |
| `GET/POST/PUT/DELETE` | `/api/v1/{base}/{engineKey}/scenarios[/{id}]` | CRUD de cenários de regressão |
| `POST` / `GET` | `/api/v1/{base}/{engineKey}/scenarios/import` · `/export` | Importação (`.json`/`.csv`/`.scesim`) e exportação |
| `POST` / `GET` | `/api/v1/{base}/{engineKey}/scenarios/run` · `/runs` | Execução em lote e histórico (`TTL 90d`) |
| `POST` / `GET` | `/api/v1/{base}/{engineKey}/backtests[/{jobId}]` | Submissão (`202`), listagem e detalhe com matriz de transição |
| `POST` / `GET` | `/api/v1/{base}/{engineKey}/backtests/{jobId}/{cancel\|divergences\|report}` | Cancelamento, divergências e export JSON/CSV |

### 5.2 Coleções MongoDB e Configuração

- **Coleções:** `test_scenarios`, `test_scenario_runs` (TTL `90d`), `backtest_jobs` e `backtest_results` (TTL `30d`), `ai_authoring_audit` (TTL `180d`).
- **Principais env vars:** `APP_REGRESSION_MAX_IMPORT_BYTES` (`2097152`), `APP_REGRESSION_MAX_SCENARIOS` (`500`), `APP_REGRESSION_RUN_TTL_SECONDS` (`7776000`), `APP_BACKTEST_MAX_CONCURRENT_JOBS` (`2`), `APP_BACKTEST_MAX_FILE_BYTES` (`20971520`), `APP_BACKTEST_MAX_ROWS` (`50000`), `APP_BACKTEST_TTL_DAYS` (`30`), `APP_AI_ENABLED` (`false`), `APP_AI_PROVIDER_URL`, `APP_AI_API_KEY_ENV_VAR`, `APP_AI_MODEL` (`gpt-4o-mini`), `APP_AI_RATE_LIMIT_PER_MINUTE` (`10`), `APP_AI_AUDIT_TTL_DAYS` (`180`).

### 5.3 Principais Erros (`ProblemDetail` — RFC 9457)

| Status | `code` | Gatilho |
| :--- | :--- | :--- |
| `409` | `DUPLICATE_SCENARIO_NAME` / `JOB_NOT_COMPLETED` / `INVALID_STATE` | Nome repetido ou exportação antes da conclusão |
| `413` | `SCENARIO_PAYLOAD_TOO_LARGE` / `BACKTEST_FILE_TOO_LARGE` | Upload acima de `2 MB` (regressão) ou `20 MB` (backtest) |
| `422` | `STATIC_ANALYSIS_BLOCKED` / `REGRESSION_GATE_FAILED` / `BACKTEST_ROW_LIMIT_EXCEEDED` / `INVALID_COUNTERFACTUAL_REQUEST` | Gates bloqueantes, excesso de `50k` linhas ou campos inválidos |
| `429` | `AI_RATE_LIMIT_EXCEEDED` | Limite de requisições por minuto do assistente de IA |
| `503` | `AI_PROVIDER_DISABLED` / `AI_PROVIDER_UNAVAILABLE` | IA desabilitada (`app.ai.enabled=false`) ou indisponível |

---

## 6. Rastreabilidade e Navegação

- **ADRs:** [ADR-0001](../../contexto/adrs/ADR-0001-arquitetura-multimodulo-control-execution-plane.md), [ADR-0003](../../contexto/adrs/ADR-0003-motor-apache-kie-dmn.md), [ADR-0011](../../contexto/adrs/ADR-0011-assistente-autoria-ia-e-contrafactuais-deterministicos.md)
- **Histórias:** [US-003](../../historias/concluidas/US-003-simular-regras-sandbox-portal.md), [US-011](../../historias/concluidas/US-011-sandbox-dmn-simulacao-portal.md), [US-019](../../historias/concluidas/US-019-analise-estatica-qualidade-regras-gaps-overlaps.md), [US-020](../../historias/concluidas/US-020-suite-testes-regressao-gate-publicacao.md), [US-023](../../historias/concluidas/US-023-backtesting-e-simulacao-em-lote-what-if.md), [US-029](../../historias/concluidas/US-029-assistente-autoria-ia-e-explicacoes-contrafactuais.md)
- **Contratos:** [contratos-rest-control-plane.md](../contratos-rest-control-plane.md)
- **Navegação:** [← 2. Motores DMN (Apache KIE)](./02-motores-padrao-omg-dmn-apache-kie.md) · [README principal](../../README.md) · [Próxima: 4. Execução Distribuída, Gateway & Streaming →](./04-execucao-distribuida-gateway-e-streaming.md)
