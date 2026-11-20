---
id: US-XXX
epico: EP-XXX
titulo: "<Título curto orientado a valor>"
status: backlog # backlog | refinada | em-desenvolvimento | concluida
prioridade: media # alta | media | baixa
regras_negocio: [] # ex: [RN-001, RN-002]
adrs: [] # ex: [ADR-0001]
atualizado_em: 2026-11-20
tags: [historia]
---

# US-XXX — `<Título da História>`

> **História Evolutiva em 4 Camadas:** crie as histórias reais dentro de `Produtos/<slug-do-projeto>/historias/backlog/US-XXX-slug.md`. Consulte [quality-gates.md](../04-qualidade/quality-gates.md) para validar DoR e DoD.

---

## Camada 1 — Visão de Negócio (`criar-historia-negocio`)

### 1.1 Contexto e Valor de Negócio
Por que esta entrega importa agora? Qual resultado mensurável gera para o usuário ou negócio?

### 1.2 Narrativa da História
- **Como** `<persona definida em personas.md>`
- **Quero** `<ação ou capacidade desejada>`
- **Para que** `<benefício ou valor de negócio claro>`

### 1.3 Regras de Negócio Vinculadas
*(Todas as regras abaixo devem estar registradas em `Produtos/<slug-do-projeto>/contexto/regras-negocio.md`)*
- `RN-XXX`: `<Resumo da regra>`

### 1.4 Critérios de Aceite de Negócio
- `CA-01`: `<Critério objetivo e verificável>`
- `CA-02`: `<Critério objetivo e verificável>`

### 1.5 Escopo, Fora de Escopo e Dependências
- **Inclui:** ...
- **Não inclui (fora de escopo desta fatia):** ...
- **Dependências:** ...

---

## Camada 2 — Refinamento Técnico / Engenharia de Software (`refinar-historia-tecnica`)

### 2.1 Análise de Impacto Arquitetural
Quais módulos/camadas serão impactados (`domain`, `application`, `adapter/in`, `adapter/out`, `frontend`)? Há necessidade de nova ADR?

### 2.2 Contratos REST (OpenAPI)
| Método e Rota | Request DTO | Response (`2xx`) | Erros (`ProblemDetail`) | Idempotência |
| :--- | :--- | :--- | :--- | :--- |
| `POST /api/v1/...` | `{ ... }` | `201 Created` | `400`, `422` | `Opcional/Obrigatório` |

### 2.3 Mensageria Kafka (KRaft)
- **Tópicos produzidos / consumidos:** `<slug-do-projeto>.<entidade>.<evento>.v1`
- **Partition Key:** `<aggregateId>`
- **Estratégia de Retry / DLT:** `<retries + *.dlt>`
- **Idempotência no consumidor:** `<controle por eventId no MongoDB>`

### 2.4 Modelagem MongoDB
- **Banco / Coleção:** `<slug_db>` / `<nome_colecao>`
- **Campos principais e tipos:** ...
- **Índices necessários:** `{ campo: 1 }` (`unique: true/false`), TTL se aplicável.

### 2.5 Impacto Frontend Angular 22+
- **Rotas:** `/...`
- **Componentes (Smart/Presentational) & Signals:** ...
- **Estados de UX:** `loading`, `empty`, `error` (`ProblemDetail`), acessibilidade.

### 2.6 Requisitos Não Funcionais (Segurança, Performance, Observabilidade)
- Validações de entrada, logs com `correlationId`, métricas, limites de payload/paginação.

### 2.7 Decomposição em Tarefas Técnicas
- [ ] **Backend Domain/Application:** ...
- [ ] **Backend Adapters (Web/Mongo/Kafka):** ...
- [ ] **Frontend Angular:** ...
- [ ] **Testes Unitários / Mutação / Integração / E2E:** ...
- [ ] **Documentação / ADR / Sync:** ...

---

## Camada 3 — Qualidade e Casos de Teste BDD (`garantir-qualidade`)

### 3.1 Cenários BDD (Gherkin)
```gherkin
Funcionalidade: <Título da funcionalidade>

  Cenário: CT-01 - Fluxo principal com sucesso
    Dado que ...
    Quando ...
    Então ...

  Cenário: CT-02 - Violação de regra de negócio RN-XXX
    Dado que ...
    Quando ...
    Então ...
```

### 3.2 Matriz de Rastreabilidade
| Regra (`RN`) | Critério (`CA`) | Caso BDD (`CT`) | Camada de Teste Automatizado |
| :--- | :--- | :--- | :--- |
| `RN-XXX` | `CA-01` | `CT-01`, `CT-02` | Unitário + Integração / E2E |

### 3.3 Alvos de Qualidade e Mutação
- **Testes Unitários:** invariantes de domínio e regras de `application` / componentes e stores Angular.
- **Mutação:** PITest (`>= 80%` no domínio/aplicação) e StrykerJS (`>= 75%`).
- **Automação:** Testcontainers (MongoDB + Kafka KRaft) e/ou Playwright E2E.

---

## Camada 4 — Registro de Entrega e Sincronização (`escrever-documentacao`)

### 4.1 Checklist Definition of Done (DoD)
- [ ] Código backend/frontend implementado segundo padrões do Cofre
- [ ] Testes unitários verdes e limiares de mutação (PITest/Stryker) atendidos
- [ ] Testes de integração/E2E relevantes verdes
- [ ] Executado e validado localmente (`rodar-projeto-local`)
- [ ] `CHANGELOG.md` do projeto, ADRs e documentos em `Produtos/<slug-do-projeto>/` (e no `vault/` se houver mudança global) sincronizados

### 4.2 Evidências e Documentos Atualizados
- **Comandos executados / Scores:** `<registrar resultados reais após execução>`
- **Arquivos atualizados no Projeto / Cofre:** `<links>`
