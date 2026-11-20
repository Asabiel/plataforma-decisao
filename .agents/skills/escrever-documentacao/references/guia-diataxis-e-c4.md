# Guia Diátaxis e Diagramas C4 em Mermaid

Referência rápida para estruturar documentos claros e diagramas padronizados.

---

## 1. Como Escolher o Formato Diátaxis

| Se o leitor pergunta... | Quadrante | Tom e Estrutura |
| :--- | :--- | :--- |
| *"Como começo do zero?"* | **Tutorial** | Passo a passo seguro, foco em aprendizado, resultado visível rápido |
| *"Como executo X tarefa específica?"* | **How-To (Runbook)** | Passos objetivos, pré-requisitos claros, comandos copiáveis |
| *"Qual é o contrato, porta ou comando exato?"* | **Referência** | Tabelas factuais, schemas, flags, sem prosa longa |
| *"Por que decidimos fazer assim?"* | **Explicação (ADR / Arquitetura)** | Contexto, alternativas, trade-offs, visão conceitual |

---

## 2. Modelos Prontos de Diagramas C4 em Mermaid

### C4 Nível 2 — Containers (Exemplo Padrão do Cofre)
```mermaid
flowchart LR
    Usuario["Usuário Web"] -->|"HTTPS / SPA (:4200)"| FE["Angular 22+ SPA"]
    FE -->|"REST JSON (:8080)"| API["Spring Boot 4 API<br/>(Java 25 Hexagonal)"]
    API -->|"Mongo Driver (:27017)"| DB[("MongoDB 8")]
    API -->|"Produce / Consume (:9092)"| K["Apache Kafka 4 KRaft"]
```

### Fluxo de Sequência Assíncrona (REST + MongoDB + Kafka)
```mermaid
sequenceDiagram
    actor U as Usuário
    participant FE as Frontend Angular
    participant API as Backend Spring Boot
    participant DB as MongoDB 8
    participant K as Kafka 4 KRaft

    U->>FE: Submete ação
    FE->>API: POST /api/v1/recurso
    API->>DB: Persiste agregado
    API->>K: Publica evento.v1 (key = aggregateId)
    API-->>FE: 201 Created
    K-->>API: Consome evento (idempotente via eventId)
```

---

## 3. Boas Práticas de Escrita Técnica

- Prefira frases curtas na voz ativa e listas com marcadores ou tabelas.
- Sempre informe **onde** rodar cada comando (ex.: *"na raiz do repositório"* ou *"em `Produtos/<slug>/apps/backend/`"*).
- Nunca duplique informações extensas em dois arquivos; aponte via link relativo para a fonte única de verdade.
