---
id: EP-008
tipo: epico
camada: contexto-projeto
status: concluido
prioridade: media
atualizado_em: 2026-12-25
tags: [epico, kafka, gateway, analytics, drift, conectores, enriquecimento]
---

# EP-008 — Escala Orientada a Eventos, Analytics e Conectividade (Onda 3)

## 1. Objetivo e Hipótese de Valor
- **Por que estamos construindo este épico?** Inspirado nas capacidades operacionais de **Provenir**, **Taktile** e **Sparkling Logic SMARTS**, grandes volumes corporativos exigem consumo assíncrono via eventos, ponto único opcional de roteamento HTTP, visibilidade contínua do desempenho real das regras e enriquecimento governado com fontes de dados externas.
- **Hipótese de negócio:** Acreditamos que entregando **avaliação assíncrona via Kafka e Gateway central**, **Decision Analytics com detecção de regras mortas e *decision drift*** e **conectores gerenciados de enriquecimento com cache e fallback** para `PER-01`, `PER-02`, `PER-03` e `PER-04`, desacoplaremos ainda mais os sistemas consumidores e reduziremos lógica duplicada de integração e pontos cegos operacionais.

---

## 2. Escopo Funcional de Alto Nível
- Consumo assíncrono `decisions.input.v1 → decisions.evaluated.v1` nos runtimes isolados (com idempotência e DLT) e novo módulo stateless `decision-gateway` roteando `/api/v1/gateway/evaluate/{engineType}/{engineKey}` sem eliminar acesso direto aos pods.
- Agregações de *hit-rate* por regra/decisão, detecção de regras mortas em janela configurável, distribuição de saídas por versão e alertas de *decision drift* consumindo `decisions.audit.v1` em consumer group dedicado.
- Cadastro seguro de conectores HTTP/REST de enriquecimento pré-avaliação com proteção anti-SSRF, segredos por referência, timeout rígido, *circuit breaker*, cache TTL em memória e fallback explícito.

### Fora de Escopo deste Épico
- Catálogo comercial pré-integrado de bureaus específicos (Serasa, Boa Vista, Experian, Plaid) — apenas o framework extensível de conectores HTTP/REST.
- Invocação de modelos ML (`PMML`/`ONNX`) (coberta em [`EP-009`](./EP-009-decision-intelligence-hibrida-e-ciclo-multi-ambiente.md)).
- Substituição do Prometheus/Grafana para séries temporais de infraestrutura de baixo nível.

---

## 3. Fatiamento Previsto em Histórias

| Ordem | História | Foco de Valor (Vertical Slice) | Status |
| :---: | :--- | :--- | :---: |
| 1 | [US-025](../../historias/concluidas/US-025-execucao-assincrona-kafka-e-gateway-central-roteamento.md) | Execução assíncrona via Kafka (`input.v1 → evaluated.v1`) e Gateway central stateless de roteamento | `concluida` |
| 2 | [US-026](../../historias/concluidas/US-026-decision-analytics-hit-rate-e-deteccao-drift.md) | Decision Analytics: *hit-rate* por regra, regras mortas e alertas de *decision drift* | `concluida` |
| 3 | [US-027](../../historias/concluidas/US-027-enriquecimento-dados-conectores-cache-fallback.md) | Conectores gerenciados de enriquecimento pré-avaliação com cache TTL, *circuit breaker* e fallback | `concluida` |

---

## 4. Dependências e Riscos de Negócio
- **Dependências diretas:** `US-005`, `US-013`, `US-016` (telemetria base), `US-017` (descoberta/readiness K8s) e **`US-024`** (fonte `decisions.audit.v1` consumida por `US-026`).
- **Risco de SSRF e latência em cascata:** conectores externos (`US-027`) podem comprometer SLAs ou expor rede interna se não tiverem allowlist rígida, timeout estrito e *circuit breaker* isolado por conector.
- **Risco de acoplamento no Gateway:** o `decision-gateway` (`US-025`) deve permanecer estritamente *stateless* (zero MongoDB, zero lógica de decisão), servindo apenas roteamento resiliente.
