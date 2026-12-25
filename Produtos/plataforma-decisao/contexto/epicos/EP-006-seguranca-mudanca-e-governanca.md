---
id: EP-006
tipo: epico
camada: contexto-projeto
status: concluido
prioridade: alta
atualizado_em: 2026-12-24
tags: [epico, governanca, seguranca, rollback, rbac, analise-estatica, regressao]
---

# EP-006 — Segurança na Mudança e Governança (Onda 1)

## 1. Objetivo e Hipótese de Valor
- **Por que estamos construindo este épico?** Inspirado nas capacidades de governança e qualidade de mudança de plataformas referência como **IBM ADS**, **Apache KIE** e **GoRules**, o próximo salto de maturidade da Plataforma de Decisão é tornar cada alteração de regra segura, revisável, testável automaticamente e reversível em segundos — tanto para motores `NATIVE` quanto `APACHE_KIE_DMN`.
- **Hipótese de negócio:** Acreditamos que entregando **rollback imutável em 1 clique com diff visual**, **análise estática de lacunas/sobreposições**, **suíte de testes de regressão como gate de publicação** e **autenticação OIDC/RBAC com aprovação 4-olhos (*Maker-Checker*)** para `PER-01`, `PER-02` e `PER-04`, reduziremos drasticamente incidentes causados por publicação de regras defeituosas ou não autorizadas.

---

## 2. Escopo Funcional de Alto Nível
- Diff estrutural entre versões publicadas (ou rascunho vs. publicada) e rollback imutável em 1 clique gerando nova versão sequencial `vN+1` com `rollbackOfVersion`.
- Análise estática determinística detectando *gaps*, *overlaps*, regras inalcançáveis e condições redundantes antes da publicação.
- Suíte de cenários de regressão versionada por motor (JSON/CSV em ambos os tipos e `.scesim` em KIE DMN) com gate obrigatório configurável na publicação.
- Autenticação OIDC/JWT, controle de acesso baseado em papéis (`VIEWER`, `AUTHOR`, `APPROVER`, `OPERATOR`, `ADMIN`) e fluxo 4-olhos (*Maker-Checker*) para ações críticas.

### Fora de Escopo deste Épico
- Provisionamento do provedor de identidade corporativo externo (Keycloak, Entra ID, Okta).
- Execução de *Shadow Mode*, *Champion/Challenger* ou *Backtesting* em lote (cobertos em [`EP-007`](./EP-007-experimentacao-segura-e-explicabilidade.md)).
- Promoção entre ambientes `DEV → HML → PRD` e multi-tenancy lógico (cobertos em [`EP-009`](./EP-009-decision-intelligence-hibrida-e-ciclo-multi-ambiente.md)).

---

## 3. Fatiamento Previsto em Histórias

| Ordem | História | Foco de Valor (Vertical Slice) | Status |
| :---: | :--- | :--- | :---: |
| 1 | [US-018](../../historias/concluidas/US-018-rollback-um-clique-e-diff-visual-versoes.md) | Rollback imutável em 1 clique (`vN+1`) e diff estrutural visual entre versões (`NATIVE` e `APACHE_KIE_DMN`) | `concluida` |
| 2 | [US-019](../../historias/concluidas/US-019-analise-estatica-qualidade-regras-gaps-overlaps.md) | Análise estática de qualidade de regras (gaps, overlaps, inalcançáveis e redundantes) com gate configurável | `concluida` |
| 3 | [US-020](../../historias/concluidas/US-020-suite-testes-regressao-gate-publicacao.md) | Suíte versionada de testes de regressão (JSON/CSV e `.scesim`) como gate obrigatório de publicação | `concluida` |
| 4 | [US-021](../../historias/concluidas/US-021-autenticacao-oidc-rbac-aprovacao-quatro-olhos.md) | Autenticação OIDC/JWT, RBAC e aprovação 4-olhos (*Maker-Checker*) para ações críticas | `concluida` |

---

## 4. Dependências e Riscos de Negócio
- **Dependências diretas:** `US-004`, `US-005`, `US-012`, `US-013` (imutabilidade `RN-006` e publicação via Outbox + Kafka).
- **Interação interna:** `US-021` (fluxo 4-olhos) envolve e protege as operações de publicação (`US-004`/`US-012`), rollback (`US-018`) e gates (`US-019`/`US-020`), respeitando a ordem: análise estática/regressão válidas antes da aprovação final.
- **Risco de adoção operacional:** gates excessivamente rígidos podem travar correções emergenciais; por isso `blockOnErrors`, `regressionGateEnabled` e `fourEyesRequired` nascem configuráveis por motor e `APP_SECURITY_ENABLED=false` preserva ergonomia no perfil local.
