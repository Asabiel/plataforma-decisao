---
id: EP-007
tipo: epico
camada: contexto-projeto
status: concluido
prioridade: alta
atualizado_em: 2026-12-25
tags: [epico, experimentacao, shadow-mode, champion-challenger, backtesting, auditoria, explainability]
---

# EP-007 — Experimentação Segura e Explicabilidade (Onda 2)

## 1. Objetivo e Hipótese de Valor
- **Por que estamos construindo este épico?** Inspirado nas capacidades centrais de plataformas de risco e decisão como **FICO Platform**, **Taktile** e **Experian PowerCurve**, evoluir da validação sintética no Sandbox para validação orientada a dados reais (sem risco financeiro nem cegueira regulatória) exige experimentação segura em produção e explicabilidade auditável de cada decisão tomada.
- **Hipótese de negócio:** Acreditamos que entregando **Shadow Mode e Champion/Challenger**, **backtesting em lote (*What-If*)** e **trilha de auditoria persistida com *Decision Trace* visual LGPD-compliant** para `PER-01`, `PER-02` e `PER-04`, aceleraremos a otimização de políticas de risco/negócio com total transparência regulatória.

---

## 2. Escopo Funcional de Alto Nível
- Execução simultânea de versão `Champion` e `Challenger` nos runtimes isolados (`NATIVE` e `APACHE_KIE_DMN`), suportando modos `SHADOW` (silencioso/assíncrono) e `SPLIT` (percentual determinístico por `routingKey`) com promoção controlada para `100%`.
- Jobs assíncronos de backtesting em lote (CSV/JSON ou amostras auditadas anonimizadas) comparando `DRAFT`/`PUBLISHED` vs. referência `PUBLISHED` com matriz de impacto.
- Emissão assíncrona não-bloqueante de eventos de auditoria com mascaramento/hash LGPD pré-emissão, persistência com TTL configurável e visualização passo a passo do *Decision Trace* no Portal.

### Fora de Escopo deste Épico
- Otimização automática de split de tráfego por *multi-armed bandit* ou aprendizado por reforço.
- Painéis analíticos agregados de *hit-rate* por regra, regras mortas e *decision drift* (cobertos em [`EP-008`](./EP-008-escala-eventos-analytics-e-conectividade.md)).
- Explicações contrafactuais automáticas via Sandbox (cobertas em [`EP-009`](./EP-009-decision-intelligence-hibrida-e-ciclo-multi-ambiente.md)).

---

## 3. Fatiamento Previsto em Histórias

| Ordem | História | Foco de Valor (Vertical Slice) | Status |
| :---: | :--- | :--- | :---: |
| 1 | [US-022](../../historias/concluidas/US-022-shadow-mode-e-champion-challenger-split-trafego.md) | Shadow Mode e Champion/Challenger com split determinístico de tráfego nos runtimes | `concluida` |
| 2 | [US-023](../../historias/concluidas/US-023-backtesting-e-simulacao-em-lote-what-if.md) | Backtesting e simulação em lote (*What-If*) com matriz comparativa de impacto | `concluida` |
| 3 | [US-024](../../historias/concluidas/US-024-trilha-auditoria-persistida-decision-trace-visual.md) | Trilha de auditoria persistida (LGPD) e visualização de *Decision Trace* passo a passo no Portal | `concluida` |

---

## 4. Dependências e Riscos de Negócio
- **Dependências diretas:** `US-004`, `US-005`, `US-012`, `US-013`, `US-017` e opcionalmente `US-021` (quando `fourEyesRequired = true` para ativação de experimentos).
- **Reuso entre histórias:** `US-023` pode reutilizar amostras anonimizadas da trilha `US-024` quando disponíveis; `US-024` já registra a variante (`CHAMPION`/`CHALLENGER`/`SHADOW`) emitida por `US-022`.
- **Risco de performance e custo de armazenamento:** a auditoria persistida e o Shadow Mode devem ser estritamente assíncronos/não-bloqueantes (`RN-008`), com mascaramento LGPD antes da publicação no Kafka e política TTL obrigatória no MongoDB.
