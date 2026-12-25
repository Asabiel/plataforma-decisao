---
id: US-023
epico: EP-007
titulo: "Executar backtesting e simulação em lote (What-If) com matriz de impacto"
status: backlog
prioridade: alta
regras_negocio: [RN-004, RN-005, RN-006, RN-009, RN-012, RN-013, RN-014, RN-024]
adrs: [ADR-0001, ADR-0003]
atualizado_em: 2026-12-24
tags: [historia, backtesting, what-if, simulacao-lote, impacto, ep-007]
---

# US-023 — Executar backtesting e simulação em lote (What-If) com matriz de impacto

> **História Evolutiva em 4 Camadas:** história em `backlog/` com Camadas 1 e 2 refinadas; aguardando Camada 3 (BDD via `garantir-qualidade`) para cumprir o DoR. Consulte [quality-gates.md](../../../../vault/04-qualidade/quality-gates.md).

---

## Camada 1 — Visão de Negócio (`criar-historia-negocio`)

### 1.1 Contexto e Valor de Negócio
Antes de ativar um experimento ou publicar uma mudança sensível (ex.: endurecer faixa de score de crédito), times de risco e negócio precisam responder: *"quantos clientes que antes eram APROVADOS passariam para REVISÃO ou NEGADO?"*. O Sandbox individual (`US-003`/`US-011`) e a suíte de regressão funcional (`US-020`) não respondem perguntas volumétricas de impacto.

Inspirado em **FICO Decision Modeler**, **Taktile** e **Sparkling Logic SMARTS**, o **Backtesting em Lote (*What-If*)** roda uma versão candidata (`DRAFT` ou `PUBLISHED`) lado a lado com uma referência `PUBLISHED` sobre um lote histórico ou amostra anonimizada e entrega uma **matriz de transição/impacto** clara no Portal.

### 1.2 Narrativa da História
- **Como** Analista de Regras de Negócio (`PER-01`) e Aprovador de Risco e Governança (`PER-04`)
- **Quero** submeter um lote de dados (CSV/JSON) ou selecionar uma amostra recente anonimizada e comparar assincronamente os resultados da versão candidata contra a versão publicada atual
- **Para que** eu mensure exatamente quantas decisões mudaram e qual o impacto agregado antes de publicar ou abrir um experimento.

### 1.3 Regras de Negócio Vinculadas
*(Registradas em [regras-negocio.md](../../contexto/regras-negocio.md))*
- `RN-004`, `RN-005`, `RN-009`, `RN-012`: Semântica determinística exata na avaliação nativa.
- `RN-006`, `RN-013`, `RN-014`: Imutabilidade, segregação `NATIVE`/`APACHE_KIE_DMN` e proteção anti-XXE / `512 KB`.
- `RN-024` *(proposta)*: Execução *read-only* assíncrona com teto de `50.000` registros / `20 MB`, comparação `1` candidata vs `1` referência `PUBLISHED`, suporte a cancelamento e matriz agregada de impacto sem vazar PII não mascarada.

### 1.4 Critérios de Aceite de Negócio
- `CA-01` **Submissão flexível e validação de limites:** Usuário cria job de backtesting escolhendo `baselineVersion` (`PUBLISHED`), `candidateTarget` (`DRAFT` ou `PUBLISHED`), `primaryOutputField` (campo para matriz de transição, ex.: `decisao`) e origem de dados: upload CSV/JSON (`<= 20 MB`, `<= 50.000` linhas) ou amostra de auditoria anonimizada (`US-024`, limitada à janela retida `retentionDays` e proporcional ao `auditPolicy.sampleRate` configurado). Excessos retornam `400`/`413`.
- `CA-02` **Execução assíncrona com progresso e cancelamento:** Job roda em segundo plano reportando estado (`QUEUED`, `RUNNING`, `COMPLETED`, `CANCELLED`, `FAILED`) e progresso (`processedCount / totalCount`). Pode ser cancelado pelo usuário enquanto não finalizado.
- `CA-03` **Matriz de impacto comparativa:** Ao concluir, exibe:
  - Total avaliado, total **inalterado** e total **alterado** (`%`).
  - Distribuição lado a lado (Baseline vs Candidata) para o `primaryOutputField`.
  - **Matriz de transição** (`De -> Para`, ex.: `APROVADO -> REVISAO: 142`).
  - Estatísticas de latência estimada (`avgMs`, `p95Ms`) e contagem de erros de schema/avaliação.
- `CA-04` **Inspeção de divergências e exportação:** Lista paginada dos registros que mudaram de decisão (mascarando campos sensíveis) e exportação do relatório agregado em JSON/CSV.
- `CA-05` **Zero impacto em produção:** Backtesting executa exclusivamente no `control-plane` (com concorrência controlada), nunca altera snapshots, não envia eventos aos runtimes e não afeta `executionsLastMinute` (`RN-017`).

### 1.5 Escopo, Fora de Escopo e Dependências
- **Inclui:** upload CSV/JSON, fonte opcional via `decision_audit_logs` (`US-024`), worker assíncrono em *Virtual Threads* com cancelamento, matriz de transição, paginação de divergências e exportação do relatório.
- **Não inclui (fora de escopo desta fatia):** execução distribuída Spark/Flink para milhões de registros; simulação financeira de P&L/default de longo prazo.
- **Dependências:** `US-003`, `US-004`, `US-011`, `US-012` (e integração opcional com `US-024` para fonte `AUDIT_SAMPLE`).

---

## Camada 2 — Refinamento Técnico / Engenharia de Software (`refinar-historia-tecnica`)

### 2.1 Análise de Impacto Arquitetural
- **Decisão Arquitetural:** evolutiva sobre [ADR-0001](../../contexto/adrs/ADR-0001-arquitetura-multimodulo-control-execution-plane.md) e [ADR-0003](../../contexto/adrs/ADR-0003-motor-apache-kie-dmn.md) — **não requer nova ADR**. Todo processamento é isolado no `control-plane` com semáforo de concorrência (`APP_BACKTEST_MAX_CONCURRENT_JOBS=2`) e pré-compilação única do `DMNRuntime` por job (evitando overhead de recompilação).
- **Backend (`control-plane` — novo pacote `com.plataformadecisao.controlplane.backtest`):**
  - `domain/model/`: `BacktestJob`, `BacktestStatus`, `BacktestSourceType` (`UPLOAD_CSV`, `UPLOAD_JSON`, `AUDIT_SAMPLE`), `BacktestImpactSummary`, `TransitionMatrixEntry(fromValue, toValue, count)`, `BacktestDivergenceRecord`.
  - `application/service/`: `BacktestJobService` (criação, cancelamento via flag atômica + persistida no MongoDB, leitura), `BacktestWorkerService` (streaming em lotes de `500` registros, atualizando progresso e respeitando `CANCELLED` entre lotes).
  - Reaproveita `RuleEvaluator` (`decision-core`) e `KieDmnSandboxService` (com `DMNRuntime` compilado uma vez para `baseline` e uma vez para `candidate`).
  - **Nota multi-réplica (`US-017`):** worker reivindica jobs `QUEUED` via `findAndModify` com `claimUntil` (mesmo padrão de Outbox Lease da `ADR-0004`).
- **Frontend Angular (`apps/frontend/src/app/features/backtesting/`):**
  - Rotas lazy `/engines/:engineKey/backtesting` e `/kie-engines/:engineKey/backtesting`.

### 2.2 Contratos REST (OpenAPI)

| Método e Rota | Request DTO / Query | Response (`2xx`) | Erros (`ProblemDetail`) | Idempotência |
| :--- | :--- | :--- | :--- | :--- |
| `POST /api/v1/{base}/{engineKey}/backtests` | Multipart: `metadata` JSON (`name`, `baselineVersion`, `candidateTarget`, `candidateVersion?`, `primaryOutputField`, `sourceType`) + `file` (se upload) | `202 Accepted` (`BacktestJobResponse`) | `400`, `404`, `413 BACKTEST_FILE_TOO_LARGE`, `422 BACKTEST_ROW_LIMIT_EXCEEDED \| INVALID_BACKTEST_CONFIG` | Não |
| `GET /api/v1/{base}/{engineKey}/backtests` | Query: `page`, `size`, `status?` | `200 OK` (`PagedResponse<BacktestJobSummary>`) | `404` | Sim (`GET`) |
| `GET /api/v1/{base}/{engineKey}/backtests/{jobId}` | — | `200 OK` (`BacktestJobDetailResponse` com `impactSummary`) | `404` | Sim (`GET`) |
| `POST /api/v1/{base}/{engineKey}/backtests/{jobId}/cancel` | — | `200 OK` (`BacktestJobResponse`) | `404`, `409 INVALID_STATE` | Sim |
| `GET /api/v1/{base}/{engineKey}/backtests/{jobId}/divergences` | Query: `page`, `size`, `fromValue?`, `toValue?` | `200 OK` (`PagedResponse<BacktestDivergenceResponse>`) | `404` | Sim (`GET`) |
| `GET /api/v1/{base}/{engineKey}/backtests/{jobId}/report` | Query: `format=json\|csv` | `200 OK` (download agregado) | `404`, `409 JOB_NOT_COMPLETED` | Sim (`GET`) |

### 2.3 Mensageria Kafka (KRaft)
- **Tópicos:** nenhum novo tópico (processamento interno assíncrono via MongoDB job queue com *claim* atômico, mantendo zero acoplamento com os brokers produtivos de decisão).

### 2.4 Modelagem MongoDB (`plataforma_decisao_db`)
- **Coleção `backtest_jobs`:**
  - Campos: `_id`, `engineType`, `engineKey`, `name`, `status`, `sourceType`, `baselineVersion`, `candidateTarget`, `candidateVersion`, `candidateChecksumSha256`, `primaryOutputField`, `totalRows`, `processedRows`, `changedRows`, `errorRows`, `cancelRequested`, `impactSummary` (`Document`), `claimUntil`, `claimOwner`, `createdBy`, `createdAt`, `completedAt`, `expiresAt`.
  - Índices: `{ engineType: 1, engineKey: 1, createdAt: -1 }`, `{ status: 1, claimUntil: 1 }`, `{ expiresAt: 1 }` (**TTL `30` dias** configurável).
- **Coleção `backtest_results`:**
  - Campos: `_id`, `jobId`, `rowIndex`, `inputMasked` (`Document`), `baselineOutput` (`Document`), `candidateOutput` (`Document`), `changed` (`Boolean`), `errorMessage` (`String` nullable), `fromValue`, `toValue`, `expiresAt`.
  - Armazena apenas linhas com `changed = true` ou erro (evitando explosão de armazenamento para casos idênticos; contagens exatas ficam em `backtest_jobs.impactSummary`).
  - Índices: `{ jobId: 1, fromValue: 1, toValue: 1 }`, `{ expiresAt: 1 }` (**TTL `30` dias**).
- **Staging temporário de upload:** armazenado em disco temporário seguro (`emptyDir /tmp` compatível com `readOnlyRootFilesystem: true` da `US-017`) e removido imediatamente após término/cancelamento.

### 2.5 Impacto Frontend Angular 22+
- **Rotas lazy:** `/engines/:engineKey/backtesting` e `/kie-engines/:engineKey/backtesting`.
- **Componentes (`OnPush`, `Signals`):** `BacktestSubmitDialogComponent` (upload drag-and-drop acessível ou seleção `AUDIT_SAMPLE`), `BacktestProgressCardComponent` (polling enquanto `QUEUED`/`RUNNING` com botão `Cancelar`), `ImpactMatrixTableComponent` (tabela acessível de transição `De -> Para` filtrando divergências ao clicar na célula) e `BacktestDivergencesTableComponent`.
- **Estados de UX:** `loading`, `empty`, `uploading`, `running`, `cancelled`, `error` (`ProblemDetail`).

### 2.6 Requisitos Não Funcionais (Segurança, Performance, Observabilidade)
- **Segurança & LGPD:** upload em streaming validando `Content-Length` e bytes reais (`<= 20 MB`); sanitização contra *CSV Injection* no export; mascaramento de campos PII (`RN-025`) antes de gravar `backtest_results`; limpeza garantida do arquivo temporário em bloco `finally`.
- **Performance:** processamento em *streaming* (sem carregar arquivo inteiro em memória heap); teto de `50.000` linhas e `2` jobs concorrentes por réplica para proteger CPU/memória do `control-plane`.
- **Observabilidade:** `plataforma_decisao_backtest_jobs_total` (`engineType`, `status`), `plataforma_decisao_backtest_rows_processed_total` e `plataforma_decisao_backtest_duration_seconds`.

### 2.7 Decomposição em Tarefas Técnicas
- [ ] **Backend Domain/Application:** Criar pacote `backtest` com cálculo de `TransitionMatrix`, streaming CSV/JSON, limite de linhas, cancelamento cooperativo e *claim* atômico `findAndModify`.
- [ ] **Backend Adapters (Web/Mongo):** Expor endpoints `/backtests*`, criar coleções `backtest_jobs`/`backtest_results` com TTL `30d`, tratamento `413` e integração opcional com `decision_audit_logs` (`US-024`).
- [ ] **Frontend Angular:** Criar feature `features/backtesting/` com wizard de envio, polling de progresso, matriz de transição clicável e exportação de relatório.
- [ ] **Testes Unitários / Mutação / Integração / E2E:** Unitários de parsing CSV/JSON, matriz de transição e cancelamento; Testcontainers MongoDB validando *claim* concorrente e TTL; PITest `>= 80%`; Vitest/StrykerJS `>= 75%`; Playwright E2E cobrindo upload -> conclusão -> matriz de impacto.
- [ ] **Documentação / Sync:** Atualizar `contratos-rest-control-plane.md`, promover `RN-024` para `ativa` e atualizar `CHANGELOG.md`.

---

## Camada 3 — Qualidade e Casos de Teste BDD (`garantir-qualidade`)

> *A ser preenchida pela habilidade `garantir-qualidade` (Modo 1: BDD) antes de mover a história para `refinadas/`.*

---

## Camada 4 — Registro de Entrega e Sincronização (`escrever-documentacao`)

> *A ser preenchida ao concluir implementação, testes e validação local.*
