---
id: US-005
epico: EP-002
titulo: "Executar motor isolado configurável com avaliação síncrona REST e hot-reload"
status: backlog
prioridade: alta
regras_negocio: [RN-004, RN-005, RN-007, RN-008, RN-009]
adrs: []
atualizado_em: 2026-11-20
tags: [historia, execution-plane, runtime-isolado, rest, hot-reload]
---

# US-005 — Executar motor isolado configurável com avaliação síncrona REST e hot-reload

> **História Evolutiva em 4 Camadas:** Consulte [quality-gates.md](../../../../vault/04-qualidade/quality-gates.md) para validar DoR e DoD.

---

## Camada 1 — Visão de Negócio (`criar-historia-negocio`)

### 1.1 Contexto e Valor de Negócio
Este é o coração do **Execution Plane**: um runtime template configurável (por exemplo via `ENGINE_KEY=elegibilidade-credito`) que pode ser instanciado em `1..N` containers independentes. Cada container isola completamente seu processamento em memória, garantindo alta performance na API síncrona REST e resiliência mesmo se o Portal ficar offline.

### 1.2 Narrativa da História
- **Como** Engenheiro de Plataforma (`PER-02`) e Sistema Consumidor (`PER-03`)
- **Quero** subir instâncias isoladas do runtime apontando apenas seu `ENGINE_KEY` para avaliar decisões via API REST síncrona (`POST /api/v1/evaluate`) com atualização automática via Kafka
- **Para que** cada domínio tenha isolamento físico de recursos e continue respondendo decisões mesmo durante indisponibilidade do Portal ou sobrecarga de outros motores.

### 1.3 Regras de Negócio Vinculadas
*(Registradas em [regras-negocio.md](../../contexto/regras-negocio.md))*
- `RN-004`: Avaliação `AND` intralinha e fallback.
- `RN-005`: Resolução por *Hit Policy* (`FIRST` ou `PRIORITY`).
- `RN-007`: Cada container carrega e aplica exclusivamente snapshots do seu próprio `ENGINE_KEY`.
- `RN-008`: Autonomia total em memória caso o Control Plane esteja indisponível após carga inicial.
- `RN-009`: Retorno explícito com `matched = false` e saída padrão quando nenhuma regra casar.

### 1.4 Critérios de Aceite de Negócio
- `CA-01`: Ao iniciar, o container busca o último snapshot `PUBLISHED` referente ao seu `ENGINE_KEY` e o mantém em memória; caso ainda não exista versão publicada, sobe saudável indicando que não há versão ativa.
- `CA-02`: O endpoint `POST /api/v1/evaluate` recebe o payload JSON, valida campos obrigatórios do contrato, avalia a tabela em memória e retorna `output`, `matched`, `appliedRuleId`, `engineKey` e `ruleVersion`.
- `CA-03`: Ao receber no Kafka um evento de nova versão publicada para o seu `ENGINE_KEY`, o container atualiza seu snapshot em memória sem reiniciar e ignora eventos de outros `ENGINE_KEY` (`RN-007`).
- `CA-04`: É possível rodar simultaneamente, por exemplo, 2 containers para `elegibilidade-credito` e 1 container para `alerta-fraude`, cada um respondendo apenas com suas próprias regras.

### 1.5 Escopo, Fora de Escopo e Dependências
- **Inclui:** Aplicação/módulo `engine-runtime` configurável por ambiente, carga inicial, avaliação REST síncrona e listener Kafka de hot-reload.
- **Não inclui (fora de escopo desta fatia):** Avaliação assíncrona via tópicos de entrada/saída no Kafka (próxima fase) e painel de heartbeat (`US-006`).
- **Dependências:** `US-003` (núcleo avaliador) e `US-004` (publicação e evento Kafka).

---

## Camada 2 — Refinamento Técnico / Engenharia de Software (`refinar-historia-tecnica`)
*(Pendente)*

---

## Camada 3 — Qualidade e Casos de Teste BDD (`garantir-qualidade`)
*(Pendente)*

---

## Camada 4 — Registro de Entrega e Sincronização (`escrever-documentacao`)
*(Pendente)*
