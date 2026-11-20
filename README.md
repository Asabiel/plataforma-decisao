# Cofre de Contexto (Context Vault) — Engenharia de Software Assistida por IA

Este repositório implementa um **Cofre de Contexto (Context Vault)** completo e modular para exercitar o ciclo de desenvolvimento de software assistido por Inteligência Artificial — da concepção da história de negócio até a execução local, passando por refinamento técnico, codificação, garantia de qualidade avançada e documentação viva.

---

## Estrutura do Repositório

```text
.
├── AGENTS.md                        # Roteador de contexto e guardrails para agentes de IA
├── README.md                        # Guia principal do repositório
├── CHANGELOG.md                     # Histórico de evoluções (Keep a Changelog)
├── .agents/
│   └── skills/                      # Habilidades modulares (Agent Skills / Antigravity)
│       ├── criar-historia-negocio/
│       ├── refinar-historia-tecnica/
│       ├── desenvolver-backend-java/
│       ├── desenvolver-frontend-angular/
│       ├── garantir-qualidade/
│       ├── escrever-documentacao/
│       └── rodar-projeto-local/
├── vault/                           # Cofre Global (padrões, arquitetura, qualidade, templates)
│   ├── 00-indice/                   # MOC, fluxo SDLC, catálogo de skills e glossário
│   ├── 01-produto/                  # Templates canônicos de visão, personas, RNs e épicos
│   ├── 02-arquitetura/              # Stack, padrões, convenções, contratos e ADRs globais
│   ├── 03-historias/                # Template evolutivo de histórias (_template-historia.md)
│   ├── 04-qualidade/                # Estratégia de testes, DoR/DoD e matriz QA
│   ├── 05-documentacao/             # Padrões Diátaxis, C4 e runbooks
│   └── 06-operacao-local/           # Mapa de portas, variáveis e troubleshooting
├── infra/
│   └── local/                       # Docker Compose compartilhado (MongoDB 8, Kafka 4 KRaft, UIs)
└── Produtos/                        # Todos os projetos/produtos isolados
    ├── README.md                    # Catálogo de projetos e regras de isolamento
    ├── _template-projeto/           # Blueprint copiado a cada novo projeto
    └── <slug-do-projeto>/           # Pasta própria de cada projeto (contexto, historias, docs, apps)
```

---

## Fluxo de Trabalho com IA

```mermaid
flowchart TD
    A["1. Criar História de Negócio<br/>(criar-historia-negocio)"] --> B["2. Refinamento Técnico<br/>(refinar-historia-tecnica)"]
    B --> C["3. Casos de Teste BDD<br/>(garantir-qualidade: Modo BDD)"]
    C -->|"Gate DoR"| D1["4a. Backend Java 25 / Spring Boot 4<br/>(desenvolver-backend-java)"]
    C -->|"Gate DoR"| D2["4b. Frontend Angular 22+<br/>(desenvolver-frontend-angular)"]
    D1 --> E["5. Qualidade: Unitários, Mutação e Automação<br/>(garantir-qualidade)"]
    D2 --> E
    E -->|"Gate DoD"| F["6. Documentação & Sync do Cofre<br/>(escrever-documentacao)"]
    F --> G["7. Execução e Validação Local<br/>(rodar-projeto-local)"]
```

---

## Catálogo Rápido de Habilidades

| Habilidade | Propósito | Localização |
| :--- | :--- | :--- |
| `criar-historia-negocio` | Estruturar épicos, regras de negócio e histórias INVEST com foco em valor | [SKILL.md](.agents/skills/criar-historia-negocio/SKILL.md) |
| `refinar-historia-tecnica` | Evoluir histórias com arquitetura, contratos REST/Kafka, MongoDB, Angular e RNFs | [SKILL.md](.agents/skills/refinar-historia-tecnica/SKILL.md) |
| `desenvolver-backend-java` | Implementar APIs e consumers em Java 25, Spring Boot 4.1.x, MongoDB e Kafka KRaft | [SKILL.md](.agents/skills/desenvolver-backend-java/SKILL.md) |
| `desenvolver-frontend-angular` | Implementar interfaces reativas em Angular 22+ (Signals, Zoneless, Standalone) | [SKILL.md](.agents/skills/desenvolver-frontend-angular/SKILL.md) |
| `garantir-qualidade` | Atuar em BDD nas histórias, testes unitários, mutação (PITest/Stryker) e E2E/Testcontainers | [SKILL.md](.agents/skills/garantir-qualidade/SKILL.md) |
| `escrever-documentacao` | Redigir READMEs, ADRs, diagramas C4, CHANGELOG, runbooks e sincronizar o Cofre | [SKILL.md](.agents/skills/escrever-documentacao/SKILL.md) |
| `rodar-projeto-local` | Verificar ambiente, subir MongoDB + Kafka KRaft via Docker e validar healthchecks | [SKILL.md](.agents/skills/rodar-projeto-local/SKILL.md) |

---

## Stack Tecnológica de Referência

- **Backend:** Java 25 LTS, Spring Boot 4.1.x (última GA), Spring Data MongoDB, Spring for Apache Kafka 4.x, Jackson 3, Maven Wrapper.
- **Banco e Mensageria:** MongoDB 8.x, Apache Kafka 4.2.x (modo KRaft, sem ZooKeeper).
- **Frontend:** Angular 22.x (Standalone Components, Signals, Zoneless, `OnPush`, `@angular/build`).
- **Qualidade:** JUnit 6, AssertJ, Mockito, PITest 1.30+, Testcontainers, Awaitility, Vitest, StrykerJS, Playwright.
- **Infraestrutura Local:** Docker Compose com Kafbat Kafka UI (`:8085`) e Mongo Express (`:8086`).

---

## Como Começar Seu Primeiro Exercício

1. **Crie a pasta do projeto em `Produtos/`:** copie [Produtos/\_template-projeto/](Produtos/_template-projeto/README.md) para `Produtos/<slug-do-projeto>/` (ou peça ao agente) e registre-o em [Produtos/README.md](Produtos/README.md).
2. **Defina o contexto inicial do produto:** preencha `Produtos/<slug-do-projeto>/contexto/visao-produto.md` e `personas.md` (ou peça ao agente para ajudar a defini-los).
3. **Crie a primeira história:** peça *"Use a skill criar-historia-negocio para criar a história US-001 no projeto <slug-do-projeto> sobre..."*.
4. **Evolua tecnicamente:** peça *"Use a skill refinar-historia-tecnica para refinar a história US-001 do projeto <slug-do-projeto>"*.
5. **Adicione cenários BDD (DoR):** peça *"Use a skill garantir-qualidade para escrever os casos de teste BDD da US-001"*.
6. **Desenvolva e valide:** acione `desenvolver-backend-java`, `desenvolver-frontend-angular`, `garantir-qualidade` (unitários, mutação e automação) e `escrever-documentacao`.
7. **Rode tudo localmente:** peça *"Use a skill rodar-projeto-local para verificar os pré-requisitos e subir o ambiente local"*.

Para detalhes completos de navegação, abra o [MOC.md](vault/00-indice/MOC.md) (também ideal como página inicial caso abra a pasta `vault/` no Obsidian).

---

## Como Expandir o Cofre

- **Novas Regras ou Padrões:** adicione documentos temáticos dentro da camada correspondente em `vault/` e registre o link no [MOC.md](vault/00-indice/MOC.md).
- **Novas Decisões Arquiteturais:** crie uma nova ADR a partir de [_template-adr.md](vault/02-arquitetura/adrs/_template-adr.md).
- **Novas Habilidades:** crie uma pasta `.agents/skills/<nome-da-skill>/` contendo `SKILL.md` (com `name` e `description` no frontmatter YAML) e subpastas opcionais `references/`, `resources/` e `scripts/`, atualizando depois o [catalogo-habilidades.md](vault/00-indice/catalogo-habilidades.md) e `AGENTS.md`.
