---
tipo: checkpoint-sessao
camada: contexto-projeto
projeto: plataforma-decisao
status: ativo
atualizado_em: 2026-11-20
tags: [sessao, checkpoint, retomada, plataforma-decisao]
---

# Estado da Sessão e Checkpoint — Plataforma Interna de Decisão

> **Como retomar na próxima sessão:** peça ao agente para ler este arquivo (`Produtos/plataforma-decisao/contexto/estado-sessao.md`) antes de continuar o trabalho, aplicando *Progressive Disclosure*.

---

## 1. Resumo do Que Já Foi Concluído

### Infraestrutura do Cofre Global (`vault/`, `.agents/skills/`, `infra/local/`, `Produtos/`)
- Repositório Git inicializado na raiz com `AGENTS.md`, `README.md`, `CHANGELOG.md`, `.gitignore` e `.editorconfig`.
- **7 Habilidades Modulares** criadas e validadas em `.agents/skills/`:
  `criar-historia-negocio`, `refinar-historia-tecnica`, `desenvolver-backend-java`, `desenvolver-frontend-angular`, `garantir-qualidade`, `escrever-documentacao`, `rodar-projeto-local`.
- **Cofre Global** em `vault/` estruturado em 7 camadas (`00-indice` a `06-operacao-local`), incluindo `ADR-0001` (Cofre e Stack) e `ADR-0002` (Organização Multiprojetos em `Produtos/`).
- **Infraestrutura Local** definida em `infra/local/docker-compose.yml` (MongoDB 8, Apache Kafka 4.2.2 KRaft, Kafbat UI `:8085`, Mongo Express `:8086`).

### Projeto Ativo: `plataforma-decisao` (`Produtos/plataforma-decisao/`)
- Pasta criada a partir de `Produtos/_template-projeto/` e registrada em [Produtos/README.md](../../../Produtos/README.md).
- **Decisões de Produto Acordadas:**
  - **Arquitetura Conceitual:** Control Plane único (Portal Angular + API Gestora) + Execution Plane isolado (template configurável de motor por `ENGINE_KEY` em `1..N` containers autônomos em memória).
  - **Formato Inicial das Regras:** Tabela de Decisão + Condições JSON (estilo DMN simplificado, *Hit Policies* `FIRST` e `PRIORITY`), desenhado de forma extensível para suportar **CEL** ou **Python sandboxed** no futuro.
  - **Forma de Execução:** Começar com execução **síncrona REST** (`POST /api/v1/evaluate`) e evoluir posteriormente para execução **assíncrona via Kafka**; distribuição de snapshots publicados e heartbeats via Kafka KRaft.
  - **Domínios de Exemplo:** `elegibilidade-credito` e `alerta-fraude`.
- **Artefatos de Negócio e Arquitetura Criados:**
  - [visao-produto.md](./visao-produto.md), [personas.md](./personas.md), [glossario-dominio.md](./glossario-dominio.md), [regras-negocio.md](./regras-negocio.md) (`RN-001` a `RN-010`).
  - Épicos: [EP-001](./epicos/EP-001-portal-parametrizacao-regras.md) e [EP-002](./epicos/EP-002-runtime-isolado-sincrono-observabilidade.md).
  - ADRs do Projeto: [ADR-0001](./adrs/ADR-0001-arquitetura-multimodulo-control-execution-plane.md) (Reactor Maven multi-módulo `decision-core`, `control-plane`, `engine-runtime`).
  - Histórias no `backlog/`: `US-001` (Camadas 1 e 2 completas) e `US-002` a `US-006` (Camada 1 completa).

---

## 2. Onde Paramos (Status Atual do SDLC)

- **Fase atual:** **US-001** concluiu a **Fase 2 (Refinamento Técnico)** e aguarda a **Fase 3 (Casos de Teste BDD)** para cumprir o DoR e avançar para `historias/refinadas/`.
- **Nenhum código foi gerado ainda** em `Produtos/plataforma-decisao/apps/`.

---

## 3. Pontos de Atenção do Ambiente Local (Diagnosticados em 2026-11-20)

- `Java 25.0.1 LTS` está no `PATH`, porém `JAVA_HOME` aponta para JDK 21 (`C:\Program Files\Eclipse Adoptium\jdk-21.0.7.6-hotspot\`). Ajustar `JAVA_HOME` para o JDK 25 antes de compilar com Maven.
- `Docker` / `Docker Compose` e `ng` (Angular CLI global) não estavam disponíveis no `PATH` no momento do diagnóstico inicial.

---

## 4. Próximo Passo Recomendado na Nova Sessão

Executar a **Fase 3 (Casos de Teste BDD — Modo 1)** na `US-001` para completar o DoR antes de iniciar a implementação:

> **Prompt sugerido para retomar:**
> *"Use a skill `garantir-qualidade` para escrever os casos de teste BDD (Camada 3) da `US-001` do projeto `plataforma-decisao` e validar o DoR."*
