---
id: ADR-0001
tipo: adr
camada: contexto-projeto
status: aceita
data: 2026-11-20
atualizado_em: 2026-11-20
decisores: [Usuário, Agente Arquiteto]
tags: [adr, arquitetura, multimodulo, control-plane, execution-plane, decision-core]
---

# ADR-0001 — Arquitetura Multi-Módulo (`decision-core`, `control-plane` e `engine-runtime`)

## Contexto e Declaração do Problema
A **Plataforma Interna de Decisão** precisa conciliar dois objetivos arquiteturais fundamentais:

1. **Portal Único de Parametrização (Control Plane):** gerenciar motores, contratos tipados de entrada/saída, tabelas de decisão em rascunho, simulação pré-publicação (Sandbox), versões publicadas e painel de topologia.
2. **Motores de Execução Isolados (Execution Plane):** rodar instâncias independentes (`1..N` containers configuráveis por `ENGINE_KEY`) que validam entradas e avaliam regras com **exatamente a mesma semântica** executada no Sandbox do Control Plane, sem compartilhamento de estado de execução nem acoplamento ao banco do portal durante a avaliação.

Se o núcleo de contratos e avaliação de regras for duplicado em projetos distintos, qualquer evolução de operadores, validações ou formatos futuros (como CEL ou Python sandboxed) corre o risco de gerar divergência entre o que o analista testou no portal e o que o container executou em produção.

---

## Fatores de Decisão
- **Isolamento físico de execução:** o processo do Control Plane e cada instância de Execution Plane precisam rodar em JVMs e containers separados.
- **Consistência semântica absoluta:** validação de contratos (`RN-001`, `RN-002`) e avaliação de regras devem possuir uma única implementação compartilhada.
- **Pureza hexagonal e testabilidade:** o núcleo de domínio/avaliação deve ser Java 25 puro, rápido para testes unitários (JUnit 6) e mutação (PITest).
- **Simplicidade de build no repositório:** compilar, testar e evoluir tudo de forma coesa dentro de `Produtos/plataforma-decisao/apps/backend/`.

---

## Opções Consideradas
1. **Monólito único (`control-plane` executando também a avaliação de produção):**
   Rejeitada porque viola o requisito central de isolamento físico de processamento por container/motor.
2. **Dois projetos Java/Maven totalmente independentes sem biblioteca compartilhada:**
   Rejeitada por duplicar Value Objects, validadores de contrato e motor avaliador, aumentando drift entre Sandbox e Runtime.
3. **Reactor Maven Multi-Módulo (`decision-core`, `control-plane` e `engine-runtime`):**
   Escolhida por combinar empacotamento/execução em containers separados com reuso garantido do domínio compartilhado em Java 25 puro.

---

## Decisão Tomada
Adotar um **Reactor Maven Multi-Módulo** em `Produtos/plataforma-decisao/apps/backend/` com os seguintes módulos e responsabilidades:

1. **`decision-core` (Biblioteca Java 25 pura — sem Spring, MongoDB ou Kafka):**
   - Introduzido na `US-001` com os Value Objects e invariantes de contrato do motor (`EngineKey`, `FieldType`, `InputFieldDefinition`, `OutputFieldDefinition`, `EngineContract`, exceções de domínio puras).
   - Expandido nas histórias seguintes (`US-002` a `US-005`) com o modelo extensível `sealed interface RuleDefinition` (começando por Tabela de Decisão) e o avaliador determinístico reutilizado tanto pelo Sandbox (`control-plane`) quanto pelo runtime isolado (`engine-runtime`).
2. **`control-plane` (Aplicação Spring Boot 4.1.x — porta local padrão `8080`):**
   - Implementada em Arquitetura Hexagonal, dona do banco MongoDB `plataforma_decisao_db` e produtora dos eventos de publicação no Kafka (`plataforma-decisao.rules.published.v1` a partir da `US-004`).
   - Consome `decision-core` para garantir que todo cadastro, edição e simulação siga as mesmas invariantes do runtime.
3. **`engine-runtime` (Aplicação Spring Boot 4.1.x — introduzida na `US-005`, portas `8081+`):**
   - Template configurável por `ENGINE_KEY`, empacotado e executado em `1..N` containers isolados, mantendo snapshots em memória e recebendo atualizações via Kafka.
   - Consome `decision-core` para validar payloads contra o contrato do motor e avaliar as regras em memória.

---

## Consequências

### Positivas
- **Garantia de paridade Sandbox vs. Produção:** a mesma biblioteca `decision-core` valida contratos e avalia regras nos dois planos.
- **Isolamento preservado:** `control-plane` e `engine-runtime` geram artefatos/containers distintos com ciclos de vida, recursos e escala independentes.
- **Extensibilidade preparada:** novos formatos futuros (CEL, Python sandboxed) entram como novas implementações no `decision-core` ou extensões plugáveis sem quebrar o modelo hexagonal.
- **Excelente alvo de mutação:** `decision-core` sem frameworks atinge execução de JUnit 6 e PITest extremamente rápida.

### Negativas / Trade-offs e Mitigações
- **Cuidado com acoplamento acidental ao `decision-core`:** qualquer dependência de Spring/Jackson/Mongo no módulo compartilhado contaminaria os dois planos.
  *Mitigação:* manter o `pom.xml` de `decision-core` sem starters Spring e validar na revisão que apenas JDK 25 padrão seja importado.
- **Build multi-módulo inicial levemente mais estruturado que um `pom.xml` único:**
  *Mitigação:* usar reactor Maven padrão com `./mvnw test` / `./mvnw verify` na raiz de `Produtos/plataforma-decisao/apps/backend/`.

---

## Links e Referências
- História relacionada: [US-001](../../historias/em-desenvolvimento/US-001-cadastrar-motor-decisao.md)
- Visão do Produto: [visao-produto.md](../visao-produto.md)
- Padrões Arquiteturais Globais: [padroes-arquitetura.md](../../../../vault/02-arquitetura/padroes-arquitetura.md)
