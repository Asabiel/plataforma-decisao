---
id: ADR-0001
tipo: adr
camada: 02-arquitetura
status: aceita
data: 2026-11-20
atualizado_em: 2026-11-20
decisores: [Usuário, Agente Arquiteto]
tags: [adr, cofre-contexto, stack, java25, spring-boot-4, angular22, kafka-kraft, mongodb]
---

# ADR-0001 — Adoção do Cofre de Contexto Modular e Stack Base de Referência

## Contexto e Declaração do Problema
O repositório tem como objetivo exercitar o desenvolvimento completo de software assistido por Inteligência Artificial — abrangendo histórias de negócio, refinamento técnico, codificação fullstack, qualidade avançada (BDD, testes unitários, testes de mutação e automação), documentação contínua e execução local.

Sem uma estruturação modular de contexto, prompts extensos degradam o raciocínio do agente, consomem tokens desnecessariamente e causam perda de alinhamento (*drift*) entre regras de negócio, arquitetura, testes e código.

---

## Fatores de Decisão
- **Economia e precisão de contexto:** aplicar *Progressive Disclosure* compatível com Antigravity/Agent Skills (`.agents/skills/`) e navegação humana (`vault/`).
- **Modernidade tecnológica (Nov/2026):** exercitar versões atuais de Java, Spring Boot, Kafka, MongoDB e Angular.
- **Qualidade verificável:** suportar nativamente JUnit 6, PITest, Testcontainers, Vitest, StrykerJS e Playwright.
- **Execução local simples:** infraestrutura autocontida via Docker Compose sem dependência legada de ZooKeeper.

---

## Opções Consideradas
1. **Arquivo único monolítico de instruções (`AGENTS.md` gigante)** — Rejeitada por saturar a janela de contexto e dificultar manutenção por disciplina.
2. **Cofre de Contexto modular (`vault/`) + 7 Habilidades (`.agents/skills/`) + Roteador enxuto (`AGENTS.md`)** — Escolhida.
3. **Uso de ZooKeeper vs KRaft no Kafka 4** — Apache Kafka 4.x removeu ZooKeeper; KRaft é obrigatório.
4. **Maven Wrapper vs Gradle no Backend inicial** — Escolhido Maven Wrapper como padrão inicial pela ampla estabilidade com PITest (`pitest-maven`) e Spring Boot 4.1.x, mantendo o Cofre aberto a Gradle caso necessário em serviços futuros.

---

## Decisão Tomada
1. Estruturar o repositório com o **Cofre de Contexto** em 7 camadas (`vault/00-indice` a `vault/06-operacao-local`), roteado por um `AGENTS.md` conciso e operado por **7 skills modulares** em `.agents/skills/`.
2. Padronizar a stack de referência em [tech-stack.md](../tech-stack.md): **Java 25 LTS**, **Spring Boot 4.1.x** (última GA), **MongoDB 8.x**, **Apache Kafka 4.2.x (KRaft)**, **Angular 22.x** (Standalone + Signals + Zoneless), **PITest 1.30+**, **StrykerJS**, **Testcontainers** e **Playwright**.
3. Manter a infraestrutura local em `infra/local/docker-compose.yml` com portas dedicadas (`27017`, `9092`, `8085` Kafbat Kafka UI, `8086` Mongo Express) para evitar conflito com o backend na `8080`.

---

## Consequências

### Positivas
- Agentes carregam somente o contexto pertinente à tarefa, reduzindo custo e alucinações.
- Rastreabilidade completa ponta a ponta: `Visão/RN` -> `História (Negócio + Técnico + BDD)` -> `Código` -> `Testes/Mutação` -> `Docs/Cofre`.
- Ambiente local reproduzível e pronto para o primeiro exercício.

### Negativas / Trade-offs e Mitigações
- Exige disciplina para manter o Cofre sincronizado após mudanças. *Mitigação:* checklist explícito de DoD e habilidade dedicada `escrever-documentacao` com protocolo anti-drift.
- Spring Boot 4.1.x e Jackson 3 (`tools.jackson`) trazem mudanças de pacotes frente ao Spring Boot 3.x. *Mitigação:* referências explícitas em `desenvolver-backend-java/references/java25-springboot4.md`.

---

## Links e Referências
- [MOC.md](../../00-indice/MOC.md)
- [tech-stack.md](../tech-stack.md)
- [quality-gates.md](../../04-qualidade/quality-gates.md)
