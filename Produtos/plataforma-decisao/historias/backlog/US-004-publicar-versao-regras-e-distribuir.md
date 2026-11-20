---
id: US-004
epico: EP-001
titulo: "Publicar versão imutável de regras e distribuir evento via Kafka"
status: backlog
prioridade: alta
regras_negocio: [RN-002, RN-006, RN-007]
adrs: []
atualizado_em: 2026-11-20
tags: [historia, control-plane, publicacao, kafka]
---

# US-004 — Publicar versão imutável de regras e distribuir evento via Kafka

> **História Evolutiva em 4 Camadas:** Consulte [quality-gates.md](../../../../vault/04-qualidade/quality-gates.md) para validar DoR e DoD.

---

## Camada 1 — Visão de Negócio (`criar-historia-negocio`)

### 1.1 Contexto e Valor de Negócio
Para que os motores isolados em execução passem a aplicar uma regra validada no Sandbox sem necessidade de reiniciar ou refazer deploy de containers, o Portal precisa gerar um **snapshot imutável e versionado** e notificar imediatamente os containers interessados via Kafka.

### 1.2 Narrativa da História
- **Como** Analista de Regras de Negócio (`PER-01`)
- **Quero** publicar o rascunho atual de um motor gerando uma versão numerada e imutável
- **Para que** todas as instâncias isoladas daquele motor recebam e ativem a nova regra automaticamente em segundos, mantendo histórico auditável.

### 1.3 Regras de Negócio Vinculadas
*(Registradas em [regras-negocio.md](../../contexto/regras-negocio.md))*
- `RN-002`: O motor deve ter contrato mínimo válido (ao menos 1 entrada e 1 saída) antes da publicação.
- `RN-006`: Versões publicadas são imutáveis, sequenciais (`1, 2, 3...`) e exigem ao menos 1 regra válida.
- `RN-007`: O evento de publicação carrega o `engineKey` para que apenas os containers daquele motor o apliquem.

### 1.4 Critérios de Aceite de Negócio
- `CA-01`: Ao acionar "Publicar" em um motor com rascunho válido, o Control Plane cria um snapshot `PUBLISHED` com o próximo número de versão (`v1`, `v2`...) e data/hora de publicação.
- `CA-02`: O Control Plane publica um evento no Kafka contendo o snapshot completo (ou referência + versão) identificado pelo `engineKey`.
- `CA-03`: Tentativas de publicar rascunho vazio (0 regras) ou de editar uma versão já publicada são bloqueadas (`RN-006`).
- `CA-04`: O Portal exibe o histórico de versões publicadas do motor, destacando qual é a versão ativa atual.

### 1.5 Escopo, Fora de Escopo e Dependências
- **Inclui:** Publicação imutável no MongoDB, histórico de versões no Portal e publicação do evento Kafka de distribuição.
- **Não inclui (fora de escopo desta fatia):** Recepção no container runtime (`US-005`) e rollback com 1 clique.
- **Dependências:** `US-002` (rascunho de tabela de decisão).

---

## Camada 2 — Refinamento Técnico / Engenharia de Software (`refinar-historia-tecnica`)
*(Pendente)*

---

## Camada 3 — Qualidade e Casos de Teste BDD (`garantir-qualidade`)
*(Pendente)*

---

## Camada 4 — Registro de Entrega e Sincronização (`escrever-documentacao`)
*(Pendente)*
