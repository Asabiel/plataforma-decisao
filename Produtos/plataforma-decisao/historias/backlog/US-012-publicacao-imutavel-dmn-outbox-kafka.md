---
id: US-012
epico: EP-003
titulo: "Publicar snapshots imutáveis DMN com Embedded Outbox e distribuir via Kafka"
status: backlog
prioridade: alta
regras_negocio: [RN-006, RN-007, RN-013, RN-014, RN-015]
adrs: [ADR-0001, ADR-0002]
atualizado_em: 2026-11-21
tags: [historia, apache-kie, dmn, publicacao, outbox, kafka, imutabilidade, ep-003]
---

# US-012 — Publicar snapshots imutáveis DMN com Embedded Outbox e distribuir via Kafka

> **História Evolutiva em 4 Camadas:** Consulte [quality-gates.md](../../../../vault/04-qualidade/quality-gates.md) para validar DoR e DoD.

---

## Camada 1 — Visão de Negócio (`criar-historia-negocio`)

### 1.1 Contexto e Valor de Negócio
Quando um modelo `.dmn` em rascunho é validado no Sandbox DMN (`US-011`), ele precisa ser congelado em uma versão **estritamente imutável e sequencial** (`v1`, `v2`, ...) e distribuído de forma confiável para todas as réplicas do novo microsserviço `kie-engine-runtime`.

Seguindo a decisão arquitetural da plataforma (`ADR-0002`), a publicação DMN deve garantir atomicidade sem transações multi-documento (usando *Embedded Outbox* no snapshot), idempotência via `Idempotency-Key`, integridade via hash criptográfico SHA-256 e respeito rigoroso ao teto de `512 KB` no XML `.dmn` para manter o evento Kafka sempre seguro abaixo de `1 MB`.

### 1.2 Narrativa da História
- **Como** Analista de Regras de Negócio (`PER-01`)
- **Quero** publicar versões imutáveis do rascunho `.dmn`, consultar o histórico de snapshots publicados e visualizar qualquer versão antiga em modo somente leitura no Portal
- **Para que** cada alteração em produção seja auditável, reproduzível no Sandbox e distribuída de forma garantida e ordenada para os containers Apache KIE em execução.

### 1.3 Regras de Negócio Vinculadas
*(Todas registradas em [regras-negocio.md](../../contexto/regras-negocio.md))*
- `RN-006`: Imutabilidade estrita de snapshots publicados e numeração sequencial por motor (`v1`, `v2`...).
- `RN-007`: Chave de partição por `engineKey` para ordenação e isolamento no consumo pelo runtime correspondente.
- `RN-013`, `RN-014` *(propostas)*: Publicação exige `.dmn` validado, protegido contra XXE e `<= 512 KB` antes de gravar e emitir evento.
- `RN-015` *(proposta)*: Snapshot contém todo o XML autocontido + SHA-256 para compilação independente pelo runtime.

### 1.4 Critérios de Aceite de Negócio
- `CA-01` **Publicação atômica e validações pré-publicação:** A publicação congela o XML `.dmn` do rascunho ativo com numeração sequencial (`1`, `2`, `3`...), *checksum* SHA-256, autor e notas de versão; tentativa sem rascunho válido, acima de `512 KB` ou com erro de compilação DMN é bloqueada (`404`/`422`) sem incrementar versão.
- `CA-02` **Idempotência e concorrência otimista:** Reenvios com a mesma `Idempotency-Key` e mesmo payload retornam a versão já publicada sem duplicar snapshot; reutilizar `Idempotency-Key` com payload divergente retorna conflito (`409`); divergência na versão esperada do rascunho também retorna `409`.
- `CA-03` **Imutabilidade garantida:** Operações de alteração ou exclusão sobre uma versão publicada são recusadas (`405 Method Not Allowed`), e consultas retornam o snapshot `.dmn` autocontido (`latest` e por número da versão).
- `CA-04` **Distribuição confiável em tópico dedicado:** O snapshot registra estado de despacho (`PENDING` -> `SENT`/`FAILED`) via *Embedded Outbox* com retentativa agendada e publica no tópico Kafka dedicado aos motores DMN usando `engineKey` como chave de partição, mantendo payloads abaixo do limite padrão de `1 MB` do broker (`RN-014`).
- `CA-05` **Histórico, visualizador *read-only* e re-simulação no Portal:** A área DMN do Portal lista o histórico de versões com versão ativa destacada e status de despacho, permite abrir o diagrama publicado em modo **somente leitura** e oferece atalho direto para simular aquela versão publicada no Sandbox DMN (`US-011`).

### 1.5 Escopo, Fora de Escopo e Dependências
- **Inclui:**
  - Fluxo completo de publicação DMN no backend (MongoDB append-only, Embedded Outbox, produtor Kafka em tópico DMN dedicado, endpoints `/publish` e `/versions*` e métricas).
  - Tela de histórico de versões DMN, modal de publicação, visualizador *read-only* do diagrama e integração com Sandbox `target=PUBLISHED`.
- **Não inclui (fora de escopo desta fatia):**
  - Consumo em memória pelo microsserviço `kie-engine-runtime` (`US-013`).
  - Aprovação em duas etapas (*maker-checker*) ou *rollback* automático.
- **Diretriz de Mitigação:** utilizar tópico Kafka distinto do fluxo nativo (`plataforma-decisao.kie.rules.published.v1`), garantir que o XML publicado já passe pela sanitização anti-XXE e respeite `<= 512 KB`, e usar `Embedded Outbox` compatível com MongoDB standalone.
- **Dependências:** `US-011` (`Sandbox DMN`).

---

## Camada 2 — Refinamento Técnico / Engenharia de Software (`refinar-historia-tecnica`)
> *(A preencher na etapa de refinamento técnico via skill `refinar-historia-tecnica`)*

### 2.1 Análise de Impacto Arquitetural
*(Pendente)*

### 2.2 Contratos REST (OpenAPI)
*(Pendente)*

### 2.3 Mensageria Kafka (KRaft)
*(Pendente)*

### 2.4 Modelagem MongoDB
*(Pendente)*

### 2.5 Impacto Frontend Angular 22+
*(Pendente)*

### 2.6 Requisitos Não Funcionais (Segurança, Performance, Observabilidade)
*(Pendente)*

### 2.7 Decomposição em Tarefas Técnicas
*(Pendente)*

---

## Camada 3 — Qualidade e Casos de Teste BDD (`garantir-qualidade`)
> *(A preencher na etapa BDD / DoR via skill `garantir-qualidade`)*

### 3.1 Cenários BDD (Gherkin)
*(Pendente)*

### 3.2 Matriz de Rastreabilidade
*(Pendente)*

### 3.3 Alvos de Qualidade e Mutação
*(Pendente)*

---

## Camada 4 — Registro de Entrega e Sincronização (`escrever-documentacao`)

### 4.1 Checklist Definition of Done (DoD)
- [ ] Publicação DMN, Embedded Outbox, Kafka e UI de versões implementados
- [ ] Testes unitários verdes, mutação (PITest/Stryker) e Testcontainers (MongoDB 8 + Kafka 4.2.2) aprovados
- [ ] Contratos REST/Kafka e documentação do projeto sincronizados

### 4.2 Evidências e Documentos Atualizados
- **Comandos executados / Scores:** `<registrar resultados reais após execução>`
- **Arquivos atualizados no Projeto / Cofre:** `<links>`
