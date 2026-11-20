---
tipo: glossario
camada: 00-indice
status: ativo
atualizado_em: 2026-11-20
tags: [glossario, ddd, linguagem-ubiqua]
---

# Glossário e Linguagem Ubíqua

Este documento centraliza os termos de engenharia adotados pelo Cofre de Contexto e, à medida que o produto evoluir, os termos de negócio do domínio construído (Linguagem Ubíqua).

---

## 1. Termos de Engenharia e do Cofre de Contexto

| Termo | Significado no Repositório |
| :--- | :--- |
| **Cofre de Contexto (Context Vault)** | Base modular e versionada de conhecimento (`vault/`) que mantém produto, arquitetura, histórias, qualidade e operação sincronizados para humanos e IA. |
| **Progressive Disclosure** | Técnica de carregar apenas o índice/resumo inicial e aprofundar a leitura em arquivos específicos somente quando a tarefa exigir, economizando tokens e reduzindo ruído. |
| **Skill (Habilidade)** | Pacote operacional em `.agents/skills/<nome>/` com `SKILL.md` e referências/scripts sob demanda para executar uma disciplina do SDLC. |
| **ADR (Architecture Decision Record)** | Documento MADR em `vault/02-arquitetura/adrs/` registrando contexto, opções analisadas, decisão tomada e trade-offs. |
| **DoR (Definition of Ready)** | Critérios mínimos (Camadas 1, 2 e 3 da história completas) antes de iniciar o desenvolvimento de código. |
| **DoD (Definition of Done)** | Critérios obrigatórios (código, unitários, mutação, integração/E2E, documentação/sync do Cofre e execução local) para considerar uma história concluída. |
| **RN-XXX** | Identificador único de uma Regra de Negócio registrada em `Produtos/<projeto>/contexto/regras-negocio.md` (modelo em [_template-regras-negocio.md](../01-produto/_template-regras-negocio.md)). |
| **US-XXX / EP-XXX** | Identificadores de História de Usuário (`User Story`) e Épico (`Epic`). |
| **CA-XX / CT-XX** | Identificadores de Critério de Aceite de Negócio e Caso de Teste BDD na história. |
| **KRaft** | Modo de consenso nativo do Apache Kafka 4.x que dispensa completamente o Apache ZooKeeper. |
| **DLT (Dead Letter Topic)** | Tópico Kafka destinado a mensagens que falharam após todas as tentativas de reprocessamento configuradas. |
| **Mutation Score** | Percentual de mutantes de código detectados (mortos) pela suíte de testes no PITest (Java) ou StrykerJS (TypeScript/Angular). |

---

## 2. Linguagem Ubíqua por Domínio de Produto

> Os termos específicos do domínio de cada produto devem ser registrados dentro do arquivo `Produtos/<slug-do-projeto>/contexto/glossario-dominio.md` (copiado automaticamente de `Produtos/_template-projeto/`). Utilize a tabela abaixo apenas para referência exemplificativa global.

| Termo de Negócio | Definição Oficial | Sinônimos a Evitar | Entidade / Módulo Relacionado |
| :--- | :--- | :--- | :--- |
| *(Exemplo) Pedido* | *(Solicitação formal de compra confirmada pelo cliente)* | *(Ordem, Carrinho)* | *`orders` / `US-001`* |
