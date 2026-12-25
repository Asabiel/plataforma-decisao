---
id: ADR-0011
titulo: "Assistente de Autoria por IA (Somente DRAFT) e Análise Contrafactual Determinística"
status: aceita
data: 2026-12-25
epico: EP-009
historias: [US-029]
regras_negocio: [RN-003, RN-004, RN-006, RN-012, RN-013, RN-014, RN-020, RN-021, RN-030]
---

# ADR-0011 — Assistente de Autoria por IA (Somente DRAFT) e Análise Contrafactual Determinística

## Contexto
A tradução de políticas em linguagem natural para tabelas de decisão, modelos DMN e cenários de teste consome tempo operacional. Paralelamente, analistas precisam responder perguntas *"E se?"* (contrafactuais) no Sandbox sem depender de chamadas não determinísticas a LLMs.

## Decisão
1. **Isolamento total no Control Plane (zero IA nos runtimes):**
   - Nenhuma dependência ou chamada LLM existe em `engine-runtime`, `kie-engine-runtime` ou `decision-gateway`.
   - A geração via `LlmProviderPort` (`NoOpLlmProviderAdapter` quando `app.ai.enabled=false` e `OpenAiCompatibleLlmAdapter` quando habilitado) produz exclusivamente sugestões de `DRAFT` e cenários de teste — **nunca** publica nem altera versões `PUBLISHED` (`RN-006`).
2. **Guardrails obrigatórios de segurança e LGPD (`ai/`):**
   - `PromptPiiSanitizer` redige CPF, CNPJ, e-mail e telefone para `[REDACTED_<TIPO>]` antes do envio ao provedor e antes da persistência em auditoria.
   - `SimpleRateLimiter` aplica limite de requisições por `(tenantId, actorId)`.
   - Toda sugestão é submetida aos validadores determinísticos oficiais (`RuleContractValidator`, `DecisionTableStaticAnalyzer` ou `DmnModelValidatorPort` anti-XXE) antes de ser exibida.
   - Coleção `ai_authoring_audit` persiste apenas prompt sanitizado (truncado em `240` chars), hash SHA-256, `redactedPiiCount`, `validationPassed`, latência e ator, com índice TTL de `180` dias.
3. **Solver Contrafactual 100% determinístico no `decision-core` (`CounterfactualSolver`):**
   - Executa busca *read-only* no Sandbox (`NATIVE` via `DecisionTableEvaluator` e `APACHE_KIE_DMN` com compilação única por requisição) sem qualquer LLM.
   - Suporta busca binária/grade em `BigDecimal`, inversão de `BOOLEAN` e enumeração de `STRING`/`LIST` para 1 ou 2 campos mutáveis, minimizando distância L1 normalizada com teto rígido de `1.000` iterações.

## Consequências
- **Positivas:** acelera autoria sem risco de alucinação chegar à produção; conformidade LGPD na trilha de auditoria; explicabilidade contrafactual reproduzível e barata.
- **Trade-offs:** sugestões de IA exigem revisão humana explícita antes de salvar/publicar; provedores externos precisam de configuração explícita de `app.ai.enabled=true` e chave via variável de ambiente.
