## Camada 2 — Refinamento Técnico / Engenharia de Software (`refinar-historia-tecnica`)

### 2.1 Análise de Impacto Arquitetural
- **Contexto / Módulos afetados:** `<ex: orders (backend) + features/orders (frontend)>`
- **Decisões Arquiteturais / ADRs:** `<Nenhuma nova ADR necessária | Criar ADR-XXXX para ...>`

### 2.2 Contratos REST (OpenAPI)
| Método e Rota | Request DTO | Response (`2xx`) | Erros (`ProblemDetail`) | Idempotência |
| :--- | :--- | :--- | :--- | :--- |
| `<VERBO /api/v1/...>` | `<NomeRequest>` | `<Status + NomeResponse>` | `<400, 404, 409, 422>` | `<Sim/Não>` |

*(Detalhar payloads JSON de exemplo abaixo se o contrato for novo ou alterado.)*

### 2.3 Mensageria Kafka (KRaft)
- **Tópicos produzidos:** `<tópico | N/A>`
- **Tópicos consumidos:** `<tópico | N/A>`
- **Partition Key:** `<campo>`
- **Estratégia de Retry / DLT:** `<ex: 3 retries exponenciais -> <tópico>-dlt>`
- **Idempotência / Outbox:** `<estratégia adotada>`

### 2.4 Modelagem MongoDB
- **Coleções impactadas:** `<coleção>`
- **Campos / Tipos:** `<campos novos ou alterados>`
- **Índices obrigatórios:** `<chave + opções unique/TTL>`
- **Migração / Retrocompatibilidade:** `<documentos antigos com campo ausente?>`

### 2.5 Impacto Frontend Angular 22+
- **Rotas:** `<rotas lazy-loaded>`
- **Componentes Smart (`pages/`) & Presentational (`ui/`):** `<lista>`
- **Store / Service (`data/`) & Signals:** `<signals, computed, httpResource/HttpClient>`
- **UX, Erros & Acessibilidade:** `<loading skeleton/spinner, empty state, mapeamento ProblemDetail, ARIA>`

### 2.6 Requisitos Não Funcionais (Segurança, Performance, Observabilidade)
- **Segurança & Validação:** ...
- **Performance & Limites:** ...
- **Observabilidade (Logs/Métricas/Tracing):** ...

### 2.7 Decomposição em Tarefas Técnicas
- [ ] **T1 — Backend Domain & Application:** ...
- [ ] **T2 — Backend Persistence (MongoDB) & Messaging (Kafka):** ...
- [ ] **T3 — Backend REST Adapter & OpenAPI:** ...
- [ ] **T4 — Frontend Angular (Models, Data, UI, Pages, Rotas):** ...
- [ ] **T5 — Qualidade (Unitários, Mutação PITest/Stryker, Testcontainers, Playwright):** ...
- [ ] **T6 — Documentação, CHANGELOG & Sync do Cofre:** ...
