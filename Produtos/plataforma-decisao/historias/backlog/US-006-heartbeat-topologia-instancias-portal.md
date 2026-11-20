---
id: US-006
epico: EP-002
titulo: "Registrar heartbeat das instâncias isoladas e visualizar topologia no portal"
status: backlog
prioridade: media
regras_negocio: [RN-010]
adrs: []
atualizado_em: 2026-11-20
tags: [historia, execution-plane, control-plane, heartbeat, observabilidade]
---

# US-006 — Registrar heartbeat das instâncias isoladas e visualizar topologia no portal

> **História Evolutiva em 4 Camadas:** Consulte [quality-gates.md](../../../../vault/04-qualidade/quality-gates.md) para validar DoR e DoD.

---

## Camada 1 — Visão de Negócio (`criar-historia-negocio`)

### 1.1 Contexto e Valor de Negócio
Quando vários containers isolados estão rodando para diferentes motores, o time precisa de visibilidade centralizada no Portal Único para saber quantas réplicas estão vivas em cada motor e se alguma ficou com versão defasada.

### 1.2 Narrativa da História
- **Como** Engenheiro de Plataforma / SRE (`PER-02`)
- **Quero** que cada container de motor envie periodicamente seu heartbeat (com `engineKey`, `instanceId`, `activeVersion`) e o Portal exiba a topologia consolidada
- **Para que** eu identifique rapidamente instâncias `ONLINE`, `OFFLINE` ou `DEFASADA` em um único painel.

### 1.3 Regras de Negócio Vinculadas
*(Registradas em [regras-negocio.md](../../contexto/regras-negocio.md))*
- `RN-010`: Instância é `ONLINE` dentro da janela de heartbeat, `OFFLINE` após expiração, e sinalizada como `DEFASADA` se `activeVersion` divergir da última versão publicada do motor.

### 1.4 Critérios de Aceite de Negócio
- `CA-01`: Cada container em execução emite heartbeat periódico via Kafka contendo `engineKey`, `instanceId`, `activeVersion`, `startedAt` e `timestamp`.
- `CA-02`: O Control Plane processa os heartbeats e expõe a lista de instâncias agrupadas por motor.
- `CA-03`: O Portal Angular exibe um painel de Topologia mostrando por motor: total de instâncias online, versão ativa de cada container e alerta visual caso alguma instância esteja `DEFASADA` ou `OFFLINE`.

### 1.5 Escopo, Fora de Escopo e Dependências
- **Inclui:** Emissão de heartbeat no runtime, consumo no Control Plane e tela de Topologia no Angular.
- **Não inclui (fora de escopo desta fatia):** Métricas detalhadas de latência p99 ou auto-scaling automático de containers.
- **Dependências:** `US-005` (runtime isolado em execução).

---

## Camada 2 — Refinamento Técnico / Engenharia de Software (`refinar-historia-tecnica`)
*(Pendente)*

---

## Camada 3 — Qualidade e Casos de Teste BDD (`garantir-qualidade`)
*(Pendente)*

---

## Camada 4 — Registro de Entrega e Sincronização (`escrever-documentacao`)
*(Pendente)*
