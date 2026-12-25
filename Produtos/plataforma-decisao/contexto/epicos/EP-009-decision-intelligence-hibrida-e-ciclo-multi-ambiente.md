---
id: EP-009
tipo: epico
camada: contexto-projeto
status: concluido
prioridade: media
atualizado_em: 2026-12-25
tags: [epico, decision-intelligence, ml, pmml, onnx, ia, contrafactual, multi-tenancy, gitops]
---

# EP-009 — Decision Intelligence Híbrida e Ciclo de Vida Multi-Ambiente (Onda 4)

## 1. Objetivo e Hipótese de Valor
- **Por que estamos construindo este épico?** Inspirado na convergência de **Decision Intelligence** vista em **FICO Platform**, **Trisotech Decision Modeler** e **IBM ADS**, a maturidade máxima da plataforma une regras simbólicas determinísticas a modelos preditivos padronizados, acelera a autoria e explicação com IA sob guardrails rígidos e suporta governança corporativa multi-tenant e multi-ambiente (`DEV → HML → PRD` + GitOps).
- **Hipótese de negócio:** Acreditamos que entregando **execução híbrida de modelos ML (`PMML`/`ONNX`)**, **assistente de autoria por IA com análise contrafactual** e **multi-tenancy lógico, pacotes de promoção assinados e sincronização GitOps** para `PER-01`, `PER-02` e `PER-04`, posicionaremos a plataforma como solução corporativa completa de Decision Intelligence sem perda de determinismo nem auditabilidade.

---

## 2. Escopo Funcional de Alto Nível
- Registro versionado e imutável de modelos preditivos `PMML` (nativo no Apache KIE `kie-pmml`) e `ONNX` (ONNX Runtime), pré-carregados fora do caminho síncrono e invocáveis na avaliação determinística.
- Assistente de autoria por IA gerando exclusivamente rascunhos (`DRAFT`) e cenários de teste validados pelos validadores reais (nunca auto-publicando, sem envio de PII) somado à análise contrafactual *read-only* no Sandbox.
- Isolamento lógico por `tenantId` (retrocompatível com `"default"`), pacotes de promoção assinados criptograficamente entre ambientes (`DEV → HML → PRD`) e sincronização declarativa GitOps.

### Fora de Escopo deste Épico
- Treinamento distribuído de modelos ML / MLOps (pipelines de treino permanecem em plataformas de Ciência de Dados).
- Uso de LLMs no caminho crítico síncrono de decisão produtiva (`POST /api/v1/evaluate`).
- Provisionamento físico de clusters Kubernetes separados por ambiente ou tenant.

---

## 3. Fatiamento Previsto em Histórias

| Ordem | História | Foco de Valor (Vertical Slice) | Status |
| :---: | :--- | :--- | :---: |
| 1 | [US-028](../../historias/concluidas/US-028-modelos-preditivos-ml-integrados-pmml-onnx.md) | Registro versionado e execução híbrida de modelos preditivos `PMML` e `ONNX` | `concluida` |
| 2 | [US-029](../../historias/concluidas/US-029-assistente-autoria-ia-e-explicacoes-contrafactuais.md) | Assistente de autoria por IA (somente `DRAFT`) e explicações contrafactuais no Sandbox | `concluida` |
| 3 | [US-030](../../historias/concluidas/US-030-promocao-multi-ambiente-multi-tenancy-gitops.md) | Multi-tenancy lógico, pacotes de promoção assinados (`DEV → HML → PRD`) e sincronização GitOps | `concluida` |

---

## 4. Dependências e Riscos de Negócio
- **Dependências diretas:** `US-003`, `US-011`, `US-013`, `US-019` (validadores estáticos), `US-020` (cenários de regressão) e `US-021` (RBAC/4-olhos para promoção e GitOps).
- **Risco de segurança e governança em IA:** sugestões de LLM nunca podem burlar validadores nem publicar direto em produção; prompts devem ser sanitizados contra PII e limitados por cota/timeout.
- **Risco de migração multi-tenant:** a introdução de `tenantId` exige migração retrocompatível usando `"default"` para preservar 100% das coleções, tópicos e chaves existentes sem indisponibilidade.
