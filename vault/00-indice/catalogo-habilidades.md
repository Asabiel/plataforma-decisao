---
tipo: catalogo
camada: 00-indice
status: ativo
atualizado_em: 2026-11-20
tags: [skills, habilidades, prompts, catalogo]
---

# Catálogo de Habilidades (Agent Skills)

Todas as habilidades residem em `.agents/skills/` seguindo o padrão de **Progressive Disclosure**: cada `SKILL.md` carrega somente o fluxo principal e aponta para arquivos em `references/`, `resources/` e `scripts/` sob demanda.

---

## Visão Geral das 7 Habilidades

### 1. `criar-historia-negocio`
- **Arquivo:** [SKILL.md](../../.agents/skills/criar-historia-negocio/SKILL.md)
- **Papel:** Product Owner / Analista de Negócios.
- **Quando usar:** Ao estruturar um novo projeto em `Produtos/<projeto>/`, mapear épicos e regras de negócio (`RN-XXX`), escrever novas histórias de usuário (Camada 1) em `Produtos/<projeto>/historias/backlog/` ou fatiar histórias grandes usando INVEST + SPIDR.
- **Prompt de exemplo:** *"Use a skill criar-historia-negocio para criar a história US-001 no projeto gestao-pedidos."*

### 2. `refinar-historia-tecnica`
- **Arquivo:** [SKILL.md](../../.agents/skills/refinar-historia-tecnica/SKILL.md)
- **Papel:** Engenheiro de Software / Arquiteto.
- **Quando usar:** Ao evoluir uma história de `Produtos/<projeto>/historias/backlog/` com análise técnica (Camada 2): contratos REST OpenAPI, tópicos/eventos Kafka, banco/coleções/índices MongoDB, componentes Angular, RNFs, tarefas técnicas e necessidade de ADRs.
- **Prompt de exemplo:** *"Use a skill refinar-historia-tecnica para evoluir tecnicamente a história US-001 do projeto gestao-pedidos."*

### 3. `desenvolver-backend-java`
- **Arquivo:** [SKILL.md](../../.agents/skills/desenvolver-backend-java/SKILL.md)
- **Papel:** Engenheiro Backend Java 25 / Spring Boot 4.
- **Quando usar:** Ao criar o projeto backend em `Produtos/<projeto>/apps/backend/` ou implementar endpoints REST, casos de uso hexagonais, repositórios MongoDB e produtores/consumidores Kafka KRaft.
- **Prompt de exemplo:** *"Use a skill desenvolver-backend-java para implementar as tarefas de backend da US-001 em gestao-pedidos."*

### 4. `desenvolver-frontend-angular`
- **Arquivo:** [SKILL.md](../../.agents/skills/desenvolver-frontend-angular/SKILL.md)
- **Papel:** Engenheiro Frontend Angular 22+.
- **Quando usar:** Ao criar a aplicação Angular em `Produtos/<projeto>/apps/frontend/` ou implementar rotas, componentes Standalone com Signals/Zoneless, formulários tipados, serviços HTTP e tratamento de erros.
- **Prompt de exemplo:** *"Use a skill desenvolver-frontend-angular para implementar a interface da US-001 em gestao-pedidos."*

### 5. `garantir-qualidade`
- **Arquivo:** [SKILL.md](../../.agents/skills/garantir-qualidade/SKILL.md)
- **Papel:** QA Engineer / SDET (Hub Modular em 4 Modos).
- **Quando usar:**
  1. Escrever casos de teste BDD (Gherkin) na Camada 3 das histórias;
  2. Criar ou auditar testes unitários de alta qualidade (JUnit 6 / Vitest);
  3. Configurar e executar testes de mutação (PITest para Java 25 / StrykerJS para Angular);
  4. Implementar testes automatizados de integração (Testcontainers + Awaitility) e E2E (Playwright).
- **Prompts de exemplo:**
  - *"Use a skill garantir-qualidade para criar os casos de teste BDD da US-001."*
  - *"Use a skill garantir-qualidade para rodar os testes de mutação do backend e eliminar mutantes sobreviventes."*

### 6. `escrever-documentacao`
- **Arquivo:** [SKILL.md](../../.agents/skills/escrever-documentacao/SKILL.md)
- **Papel:** Documentation Writer.
- **Quando usar:** Ao criar/atualizar READMEs, ADRs, diagramas C4/Mermaid, contratos OpenAPI/AsyncAPI, runbooks, `CHANGELOG.md` ou executar a sincronização anti-drift do `vault/` ao concluir uma história.
- **Prompt de exemplo:** *"Use a skill escrever-documentacao para sincronizar o Cofre de Contexto e atualizar o CHANGELOG após a US-001."*

### 7. `rodar-projeto-local`
- **Arquivo:** [SKILL.md](../../.agents/skills/rodar-projeto-local/SKILL.md)
- **Papel:** DevEx / Operação Local.
- **Quando usar:** Para validar pré-requisitos da máquina, subir MongoDB + Kafka KRaft + UIs via Docker Compose, rodar backend e frontend localmente ou diagnosticar falhas com o healthcheck.
- **Prompt de exemplo:** *"Use a skill rodar-projeto-local para checar pré-requisitos e subir o ambiente Docker local."*
