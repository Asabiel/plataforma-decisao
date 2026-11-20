# Plataforma Interna de Decisão (`Produtos/plataforma-decisao/`)

Plataforma distribuída de motores de regras isolados (Execution Plane em containers independentes e configuráveis por `ENGINE_KEY`) geridos por um **Portal Único de Parametrização** (Control Plane).

---

## Visão Geral e Configuração de Isolamento

- **Slug do Projeto:** `plataforma-decisao`
- **Banco MongoDB (na infra compartilhada):** `plataforma_decisao_db`
- **Prefixo de Tópicos Kafka:** `plataforma-decisao.<entidade>.<evento>.v1`
- **Portas Locais Previstas:**
  - Portal / Control Plane Backend: `8080`
  - Portal Frontend Angular: `4200`
  - Instâncias de Motor Isolado (`engine-runtime`): `8081`, `8082`, `8083`, ... (parametrizáveis por container)

---

## Arquitetura Conceitual

```mermaid
flowchart LR
    UI["Portal Único (Angular 22+)<br/>Parametrização, Sandbox & Topologia"] -->|"REST (:8080)"| CP["Control Plane<br/>(Spring Boot 4 + Java 25)"]
    CP -->|"plataforma_decisao_db"| DB[("MongoDB 8")]
    CP -->|"Publica versão (rules.published.v1)"| K["Apache Kafka 4 KRaft"]
    K -->|"Hot-reload snapshot"| E1["Motor Isolado: elegibilidade-credito<br/>(1..N containers)"]
    K -->|"Hot-reload snapshot"| E2["Motor Isolado: alerta-fraude<br/>(1..N containers)"]
    E1 -->|"Heartbeat (runtime.heartbeat.v1)"| K
    E2 -->|"Heartbeat (runtime.heartbeat.v1)"| K
    Client["Sistemas Consumidores"] -->|"POST /api/v1/evaluate (REST Síncrono)"| E1
    Client -->|"POST /api/v1/evaluate (REST Síncrono)"| E2
```

---

## Navegação do Projeto

- **Checkpoint Atual da Sessão:** [estado-sessao.md](./contexto/estado-sessao.md)
- **Contexto de Negócio:** [visao-produto.md](./contexto/visao-produto.md), [personas.md](./contexto/personas.md), [regras-negocio.md](./contexto/regras-negocio.md), [glossario-dominio.md](./contexto/glossario-dominio.md)
- **Épicos:** [EP-001](./contexto/epicos/EP-001-portal-parametrizacao-regras.md), [EP-002](./contexto/epicos/EP-002-runtime-isolado-sincrono-observabilidade.md)
- **ADRs do Projeto:** [ADR-0001](./contexto/adrs/ADR-0001-arquitetura-multimodulo-control-execution-plane.md), [ADR-0002](./contexto/adrs/ADR-0002-modelo-regras-outbox-fanout-runtime.md)
- **Histórias:** `historias/backlog/`, `historias/refinadas/`, `historias/em-desenvolvimento/`, `historias/concluidas/`
- **Aplicações:** [apps/backend/](./apps/backend/README.md) e [apps/frontend/](./apps/frontend/README.md)
- **Changelog do Produto:** [CHANGELOG.md](./CHANGELOG.md)

---

## Padrões Globais de Engenharia

Este projeto segue integralmente o Cofre Global e o fluxo SDLC assistido por IA:
- [MOC.md](../../vault/00-indice/MOC.md)
- [fluxo-sdlc-ia.md](../../vault/00-indice/fluxo-sdlc-ia.md)
- [Infraestrutura Local Compartilhada](../../infra/local/docker-compose.yml)
