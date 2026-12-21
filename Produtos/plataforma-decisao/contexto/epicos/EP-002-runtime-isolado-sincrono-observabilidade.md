---
id: EP-002
tipo: epico
camada: contexto-projeto
status: concluido
prioridade: alta
atualizado_em: 2026-11-22
tags: [epico, execution-plane, runtime-isolado, rest, observabilidade]
---

# EP-002 — Runtime Isolado de Execução Síncrona e Observabilidade

## 1. Objetivo e Hipótese de Valor
- **Por que estamos construindo este épico?** Garantir que cada motor opere em um ou mais containers próprios e configuráveis (`ENGINE_KEY`), com isolamento total de processamento, autonomia em memória e visibilidade no Portal Único.
- **Hipótese de negócio:** Acreditamos que entregando um **template de runtime isolado com avaliação REST síncrona, hot-reload via Kafka e heartbeat** para o Engenheiro de Plataforma (`PER-02`) e Sistemas Consumidores (`PER-03`), eliminaremos indisponibilidade cruzada entre domínios e daremos visibilidade em tempo real da topologia ativa.

---

## 2. Escopo Funcional de Alto Nível
- Runtime configurável por `ENGINE_KEY` carregando apenas regras publicadas do seu motor.
- Avaliação síncrona via `POST /api/v1/evaluate` usando snapshot em memória (autônomo mesmo sem o Portal).
- Hot-reload automático ao receber publicação de nova versão via Kafka.
- Emissão de heartbeat e painel de topologia/saúde no Portal (`ONLINE`, `OFFLINE`, `DEFASADA`).

### Fora de Escopo deste Épico
- Avaliação assíncrona via tópicos Kafka (`input.v1` -> `evaluated.v1`) — prevista para a etapa seguinte após consolidação do síncrono.
- Gateway central de roteamento dinâmico.

---

## 3. Fatiamento Previsto em Histórias

| Ordem | História | Foco de Valor (Vertical Slice) | Status |
| :--- | :--- | :--- | :--- |
| 1 | `US-005` | Executar motor isolado configurável com avaliação síncrona REST e hot-reload | `concluida` |
| 2 | `US-006` | Registrar heartbeat das instâncias isoladas e visualizar topologia no portal | `concluida` |
| 3 | `US-008` | Estrutura E2E integrada com casos da `US-007` gerando evidências de desempenho, resultado da execução e vídeo do portal | `concluida` |

---

## 4. Dependências e Riscos de Negócio
- Depende da publicação de versões definidas em `EP-001` (`US-004`).
- Cuidado para que dois motores diferentes nunca compartilhem estado em memória ou consumam snapshots incorretos (`RN-007`).
