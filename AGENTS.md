# Roteador de Contexto — Cofre de Contexto (Context Vault)

Este repositório adota um **Cofre de Contexto modular** para desenvolvimento de software assistido por IA, organizado segundo o princípio de **Progressive Disclosure** (Divulgação Progressiva): carregue somente os módulos e referências estritamente necessários para a tarefa atual.

> **Idioma padrão:** Português do Brasil (PT-BR) para documentação, histórias, regras de negócio e respostas. Termos técnicos consagrados permanecem em inglês (INVEST, BDD, ADR, KRaft, Signals, PITest, Stryker).

---

## 1. Regra de Ouro de Carregamento de Contexto

1. Sempre inicie consultando o índice central em [MOC.md](vault/00-indice/MOC.md) quando precisar localizar conhecimento do projeto.
2. Leia apenas a camada do cofre pertinente à atividade solicitada (Produto, Arquitetura, Histórias, Qualidade, Documentação ou Operação Local).
3. Ative a habilidade especializada em `.agents/skills/` correspondente à intenção do usuário e siga suas instruções e referências passo a passo.
4. Nunca carregue todo o diretório `vault/` de uma vez; use busca pontual e leitura seletiva.

---

## 2. Arquitetura do Repositório

| Diretório | Responsabilidade |
| :--- | :--- |
| [vault/](vault/00-indice/MOC.md) | Cofre Global: padrões técnicos, qualidade, operação local, ADRs globais e templates canônicos (`_template-*.md`). |
| `.agents/skills/` | Habilidades modulares (`SKILL.md` + `references/` + `resources/` + `scripts/`) descobertas automaticamente pelo agente. |
| [infra/local/](infra/local/docker-compose.yml) | Infraestrutura Docker Compose local compartilhada (MongoDB 8, Apache Kafka 4.2.2 em modo KRaft, Kafbat UI e Mongo Express). |
| [Produtos/](Produtos/README.md) | Projetos isolados em pastas próprias (`Produtos/<slug-do-projeto>/`), cada um com `contexto/`, `historias/`, `docs/` e `apps/` (`backend/` e `frontend/`). |

---

## 3. Roteamento de Intenções para Habilidades

| Intenção do Usuário | Habilidade em `.agents/skills/` | Contexto Inicial |
| :--- | :--- | :--- |
| Criar/fatiar história de negócio, épico ou regra de negócio | [criar-historia-negocio](.agents/skills/criar-historia-negocio/SKILL.md) | `Produtos/<projeto>/contexto/` + [\_template-visao-produto.md](vault/01-produto/_template-visao-produto.md) |
| Refinar tecnicamente história (arquitetura, APIs, Mongo, Kafka, Angular) | [refinar-historia-tecnica](.agents/skills/refinar-historia-tecnica/SKILL.md) | [tech-stack.md](vault/02-arquitetura/tech-stack.md), [padroes-arquitetura.md](vault/02-arquitetura/padroes-arquitetura.md) |
| Desenvolver backend Java 25 / Spring Boot / MongoDB / Kafka | [desenvolver-backend-java](.agents/skills/desenvolver-backend-java/SKILL.md) | [convencoes-codigo.md](vault/02-arquitetura/convencoes-codigo.md), história refinada |
| Desenvolver frontend Angular 22+ (Signals, Zoneless, Standalone) | [desenvolver-frontend-angular](.agents/skills/desenvolver-frontend-angular/SKILL.md) | [convencoes-codigo.md](vault/02-arquitetura/convencoes-codigo.md), história refinada |
| Escrever BDD, testes unitários, rodar PITest/Stryker ou Testcontainers/Playwright | [garantir-qualidade](.agents/skills/garantir-qualidade/SKILL.md) | [estrategia-testes.md](vault/04-qualidade/estrategia-testes.md), [quality-gates.md](vault/04-qualidade/quality-gates.md) |
| Escrever/atualizar docs, README, ADR, C4, CHANGELOG ou sincronizar projeto/Cofre | [escrever-documentacao](.agents/skills/escrever-documentacao/SKILL.md) | [padroes-documentacao.md](vault/05-documentacao/padroes-documentacao.md) |
| Verificar pré-requisitos, subir infra local, rodar backend/frontend, healthcheck | [rodar-projeto-local](.agents/skills/rodar-projeto-local/SKILL.md) | [ambiente-local.md](vault/06-operacao-local/ambiente-local.md), [execucao-local.md](vault/05-documentacao/runbooks/execucao-local.md) |

---

## 4. Fluxo SDLC Ponta a Ponta

`1. Negócio (US + RN)` -> `2. Refinamento Técnico` -> `3. Casos de Teste BDD (DoR)` -> `4. Desenvolvimento (Backend Java + Frontend Angular)` -> `5. Qualidade (Unitários + Mutação + Integração/E2E)` -> `6. Documentação & Sync do Cofre (DoD)` -> `7. Execução Local`

Detalhes completos dos gates e handoffs estão em [fluxo-sdlc-ia.md](vault/00-indice/fluxo-sdlc-ia.md).

---

## 5. Guardrails Obrigatórios

- **Isolamento de projetos (`Produtos/`):** Todo novo projeto deve ser criado em pasta própria `Produtos/<slug-do-projeto>/` (`kebab-case`), copiando [Produtos/\_template-projeto/](Produtos/_template-projeto/README.md) e registrando em [Produtos/README.md](Produtos/README.md). Nunca crie código de aplicação na raiz nem misture histórias/regras de produtos diferentes.
- **Rastreabilidade de negócio:** Nunca invente regras de negócio silenciosamente no código. Toda regra nova ou alterada deve ser registrada em `Produtos/<projeto>/contexto/regras-negocio.md` (modelo em [\_template-regras-negocio.md](vault/01-produto/_template-regras-negocio.md)) com ID `RN-XXX` e vinculada à história.
- **Integridade da qualidade:** Nunca enfraqueça asserções, delete testes legítimos ou exclua classes de domínio/aplicação da configuração do PITest ou StrykerJS para mascarar o mutation score.
- **Respeito aos Gates:** Não inicie implementação sem cumprir o DoR e não declare uma história concluída sem cumprir o DoD definidos em [quality-gates.md](vault/04-qualidade/quality-gates.md).
- **Segurança:** Nunca armazene segredos, tokens ou senhas produtivas em código, configs versionadas ou artefatos do Cofre; use variáveis de ambiente e `.env.example`.
- **Anti-Drift:** Qualquer mudança em arquitetura, contrato REST/Kafka, regra de negócio, porta local ou comando operacional exige atualização imediata do documento correspondente no projeto e/ou em `vault/` via habilidade `escrever-documentacao`.
- **Sincronização dos Repositórios Satélites de Produção (`plataforma-decisao`):** Os repositórios [Asabiel/motor-exemplo](https://github.com/Asabiel/motor-exemplo) (`NATIVE` / `engine-runtime`) e [Asabiel/motor-exemplo-dm](https://github.com/Asabiel/motor-exemplo-dm) (`APACHE_KIE_DMN` / `kie-engine-runtime`) fazem parte oficial do projeto (modelo Portal-First, checkouts irmãos em `C:\Users\parai\Documents\Projetos\`). Qualquer alteração em `engine-runtime`, `kie-engine-runtime`, `decision-gateway`, `infra/k8s/`, tópicos Kafka, variáveis de ambiente de runtime, probes/HA (`RN-018`) ou segredos/autenticação exige revisar e atualizar ambos os repositórios conforme [repositorios-exemplo-producao.md](Produtos/plataforma-decisao/docs/repositorios-exemplo-producao.md) e validar `node scripts/validate-values.mjs` em cada um.
