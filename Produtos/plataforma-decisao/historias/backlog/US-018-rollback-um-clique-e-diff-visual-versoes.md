---
id: US-018
epico: EP-006
titulo: "Realizar rollback imutável em 1 clique e visualizar diff estrutural entre versões"
status: backlog
prioridade: alta
regras_negocio: [RN-006, RN-007, RN-013, RN-014, RN-019, RN-022]
adrs: [ADR-0001, ADR-0002, ADR-0003]
atualizado_em: 2026-12-24
tags: [historia, rollback, diff, versionamento, governanca, ep-006]
---

# US-018 — Realizar rollback imutável em 1 clique e visualizar diff estrutural entre versões

> **História Evolutiva em 4 Camadas:** história em `backlog/` com Camadas 1 e 2 refinadas; aguardando Camada 3 (BDD via `garantir-qualidade`) para cumprir o DoR. Consulte [quality-gates.md](../../../../vault/04-qualidade/quality-gates.md).

---

## Camada 1 — Visão de Negócio (`criar-historia-negocio`)

### 1.1 Contexto e Valor de Negócio
Hoje a plataforma garante versões imutáveis (`RN-006`) e distribuição rápida via mensageria, mas não oferece comparação estrutural entre versões nem mecanismo direto de reversão. Diante de uma regra com comportamento inesperado em produção, o analista precisa abrir manualmente o snapshot antigo, copiar regras de volta para o rascunho e republicar — um processo lento e sujeito a erro humano sob pressão.

Inspirado em plataformas referência como **IBM ADS**, **GoRules** e **Taktile**, entregar **diff estrutural visual** e **rollback imutável em 1 clique** reduz o tempo de recuperação (*MTTR* de negócio) para segundos, mantendo auditoria íntegra e compatibilidade com a numeração crescente de versões.

### 1.2 Narrativa da História
- **Como** Analista de Regras de Negócio (`PER-01`) e Engenheiro de Plataforma / SRE (`PER-02`)
- **Quero** comparar visualmente quaisquer duas versões de um motor (ou rascunho contra versão publicada) e restaurar uma versão anterior validada em 1 clique como nova versão publicada
- **Para que** eu inspecione com segurança exatamente o que mudou e reverta incidentes de negócio rapidamente sem apagar histórico nem quebrar a imutabilidade.

### 1.3 Regras de Negócio Vinculadas
*(Registradas em [regras-negocio.md](../../contexto/regras-negocio.md))*
- `RN-006`: Versões publicadas permanecem estritamente imutáveis e recebem numeração sequencial crescente (`v1`, `v2`...).
- `RN-007`: A nova versão gerada por rollback é distribuída exclusivamente aos runtimes do mesmo `engineKey`.
- `RN-013`: Segregação operacional entre motores `NATIVE` e `APACHE_KIE_DMN`.
- `RN-014`: Modelos DMN restaurados preservam validação de integridade, tamanho máximo (`512 KB`) e proteção anti-XXE.
- `RN-019` *(proposta)*: Rollback cria nova versão `vN+1` com conteúdo exato de `vK` e metadado `rollbackOfVersion = vK`; diff estrutural compara versões do mesmo motor de forma determinística.
- `RN-022` *(proposta — quando ativo)*: Para motores com aprovação 4-olhos habilitada (`fourEyesRequired = true`), o rollback cria solicitação de mudança pendente de aprovação distinta.

### 1.4 Critérios de Aceite de Negócio
- `CA-01` **Diff estrutural para motores nativos (`NATIVE`):** Comparar duas versões (ou `DRAFT` vs `vK`) lista mudanças no contrato (`ADDED`, `REMOVED`, `MODIFIED`), mudança de *Hit Policy*/saída padrão e alterações por linha de regra (condições, prioridades, saídas e flag `enabled`).
- `CA-02` **Diff estrutural para motores DMN (`APACHE_KIE_DMN`):** Comparar duas versões (ou `DRAFT` vs `vK`) destaca decisões e dados de entrada adicionados/removidos/alterados e exibe diff linha a linha normalizado do XML `.dmn`.
- `CA-03` **Rollback imutável em 1 clique:** Acionar rollback para `vK` (diferente da versão ativa atual) publica `vN+1` com o mesmo conteúdo e checksum de `vK`, `rollbackOfVersion = vK`, justificativa obrigatória (`reason`) e distribuição imediata aos runtimes isolados — sem alterar nem excluir versões anteriores (`RN-006`, `RN-019`).
- `CA-04` **Bloqueio de rollback redundante ou inválido:** Solicitar rollback para versão inexistente retorna erro claro de não encontrado; solicitar rollback para a própria versão publicada mais recente é recusado como operação inválida.
- `CA-05` **Idempotência e rastreabilidade:** Repetir a mesma solicitação de rollback com a mesma chave de idempotência devolve o resultado original sem criar versão duplicada; o histórico de versões identifica visualmente badges `Rollback de vK` e link direto para comparação.
- `CA-06` **Integração limpa com 4-olhos (`US-021`):** Quando a governança 4-olhos estiver ativa no motor, o rollback não publica diretamente: cria uma solicitação de mudança do tipo `ROLLBACK` aguardando aprovação de pessoa distinta (`RN-022`).

### 1.5 Escopo, Fora de Escopo e Dependências
- **Inclui:** diff estrutural e textual (`NATIVE` e `APACHE_KIE_DMN`), endpoint/ação de rollback imutável em 1 clique, metadado `rollbackOfVersion` e UI de comparação/reversão no histórico de versões do Portal.
- **Não inclui (fora de escopo desta fatia):** merge automático entre rascunho e versão antiga; rollback em massa de múltiplos motores simultâneos; exclusão física de versões publicadas.
- **Dependências:** `US-004` / `US-005` (publicação e hot-reload `NATIVE`), `US-012` / `US-013` (publicação e hot-reload `APACHE_KIE_DMN`) e integração opcional com `US-021` (`fourEyesRequired`).

---

## Camada 2 — Refinamento Técnico / Engenharia de Software (`refinar-historia-tecnica`)

### 2.1 Análise de Impacto Arquitetural
- **Decisão Arquitetural:** evolução direta sobre [ADR-0001](../../contexto/adrs/ADR-0001-arquitetura-multimodulo-control-execution-plane.md), [ADR-0002](../../contexto/adrs/ADR-0002-modelo-regras-outbox-fanout-runtime.md) e [ADR-0003](../../contexto/adrs/ADR-0003-motor-apache-kie-dmn.md) — **não requer nova ADR**. Porque o rollback publica `vN+1` mantendo `versionNumber` estritamente crescente, os runtimes (`engine-runtime` e `kie-engine-runtime`) recebem a reversão automaticamente via CAS monotônico existente, **sem nenhuma alteração nos runtimes**.
- **Módulos e camadas impactados:**
  - **`decision-core` (`com.plataformadecisao.core.diff`):**
    - Novos value objects puros Java 25: `VersionDiffResult`, `ContractFieldDiff`, `RuleRowDiff`, `DiffChangeType` (`ADDED`, `REMOVED`, `MODIFIED`, `UNCHANGED`).
    - Novo serviço puro `DecisionTableDiffCalculator`: compara `EngineContract` + `DecisionTableDefinition` usando `rule.id` como chave de correlação e `BigDecimal.compareTo` para valores numéricos.
  - **`control-plane` (`com.plataformadecisao.controlplane.publication` e `kiedmn`):**
    - Adicionar campos opcionais `Integer rollbackOfVersion` e `String rollbackReason` em `RuleSnapshot`, `RuleVersionSummary`, `KieDmnSnapshot` e `KieDmnVersionSummary` (sem alterar o cálculo `RuleSnapshotChecksum` / `DmnSnapshotChecksum` — garantindo checksum idêntico ao da versão alvo `vK`).
    - Novos casos de uso: `CompareRuleVersionsUseCase`, `RollbackRuleVersionUseCase`, `CompareKieDmnVersionsUseCase`, `RollbackKieDmnVersionUseCase`.
    - Serviços: `VersionDiffService` e `KieDmnDiffService` (normalização XML via parser anti-XXE + diff determinístico de elementos `<decision>`/`<inputData>` + *unified diff* textual de linhas).
    - `RulePublicationService` / `KieDmnPublicationService`: suportar publicação de rollback reutilizando Embedded Outbox, `$inc`/`$max` de sequência e `idempotency_keys` / `kie_idempotency_keys`.
    - Porta opcional `ChangeApprovalGatePort` (default *allow* quando `US-021` não estiver ativa no motor) para retornar `202 Accepted` com `changeRequestId` quando `fourEyesRequired = true`.
  - **Frontend Angular (`apps/frontend/src/app/features/`):**
    - `versions/` (`NATIVE`) e `kie-engines/` (`APACHE_KIE_DMN`) reutilizando componente compartilhado em `shared/ui/version-diff-viewer/`.

### 2.2 Contratos REST (OpenAPI)

| Método e Rota | Request DTO / Query | Response (`2xx`) | Erros (`ProblemDetail`) | Idempotência |
| :--- | :--- | :--- | :--- | :--- |
| `GET /api/v1/engines/{engineKey}/versions/diff` | Query: `from={v\|DRAFT}&to={v\|DRAFT}` | `200 OK` (`RuleVersionDiffResponse`) | `400`, `404 ENGINE_NOT_FOUND \| SNAPSHOT_NOT_FOUND \| DRAFT_NOT_FOUND`, `422` | Sim (`GET`) |
| `POST /api/v1/engines/{engineKey}/versions/{versionNumber}/rollback` | `{ reason, expectedLatestVersion? }` + headers `Idempotency-Key`, `X-Actor-Id` | `201 Created` (`RuleSnapshotResponse` com `rollbackOfVersion`), `200 OK` (replay) ou `202 Accepted` (4-olhos `US-021`) | `400`, `404`, `409 OPTIMISTIC_LOCK_CONFLICT \| IDEMPOTENCY_CONFLICT`, `422 ROLLBACK_SAME_VERSION` | **Obrigatória** (`Idempotency-Key`) |
| `GET /api/v1/kie-engines/{engineKey}/versions/diff` | Query: `from={v\|DRAFT}&to={v\|DRAFT}` | `200 OK` (`KieDmnVersionDiffResponse`) | `400`, `404 KIE_ENGINE_NOT_FOUND \| KIE_SNAPSHOT_NOT_FOUND \| KIE_DRAFT_NOT_FOUND`, `422` | Sim (`GET`) |
| `POST /api/v1/kie-engines/{engineKey}/versions/{versionNumber}/rollback` | `{ reason, expectedLatestVersion? }` + headers `Idempotency-Key`, `X-Actor-Id` | `201 Created` (`KieDmnSnapshotResponse` com `rollbackOfVersion`), `200 OK` (replay) ou `202 Accepted` (4-olhos `US-021`) | `400`, `404`, `409 KIE_DRAFT_CONCURRENCY_CONFLICT \| IDEMPOTENCY_CONFLICT`, `422 ROLLBACK_SAME_VERSION` | **Obrigatória** (`Idempotency-Key`) |

- **Observação:** `from` e `to` não podem ser idênticos (`400 VALIDATION_ERROR`). `reason` é obrigatório (`5..500` caracteres). No rollback, o rascunho (`DRAFT`) ativo **não** é sobrescrito silenciosamente (a UI oferece ação opcional separada `"Copiar versão para rascunho"`).

### 2.3 Mensageria Kafka (KRaft)
- **Tópicos reutilizados (zero novos tópicos):**
  - `plataforma-decisao.rules.published.v1` (`NATIVE`)
  - `plataforma-decisao.kie.rules.published.v1` (`APACHE_KIE_DMN`)
- **Partition Key:** `engineKey` (garante ordenação monotônica `vN -> vN+1`).
- **Evolução `BACKWARD-compatible` do envelope `1.0`:** adiciona campo opcional `payload.rollbackOfVersion` (`Integer`, nullable) e `payload.rollbackReason` (`String`, nullable).
- **Retry / DLT e Idempotência:** reutiliza integralmente Embedded Outbox + `claimUntil` (`US-017`) e cache LRU de `eventId` nos runtimes (`US-005`/`US-013`).

### 2.4 Modelagem MongoDB (`plataforma_decisao_db`)
- **Coleções impactadas:** `rule_snapshots` e `kie_snapshots` (nenhuma coleção nova).
- **Novos campos opcionais:**
  - `rollbackOfVersion`: `Integer` (nullable; `null` em publicações regulares).
  - `rollbackReason`: `String` (nullable, até `500` caracteres).
- **Coleções de idempotência:** reutiliza `idempotency_keys` e `kie_idempotency_keys` diferenciando `operationType: "PUBLISH" | "ROLLBACK"` e `targetVersion` no hash de payload para evitar colisão (`409 IDEMPOTENCY_CONFLICT`).
- **Índices:** nenhum índice novo obrigatório; mantém `idx_*_engine_version_unique`, `idx_*_engine_version_desc` e `idx_*_outbox_pending_claim`.

### 2.5 Impacto Frontend Angular 22+
- **Novas rotas lazy:**
  - `/engines/:engineKey/versions/diff` (query params `from`, `to`)
  - `/kie-engines/:engineKey/versions/diff` (query params `from`, `to`)
- **Componentes (`Standalone`, `Zoneless`, `OnPush`, `Signals`):**
  - `shared/ui/version-diff-viewer/version-diff-viewer.component.ts`: visualização lado a lado/unificada acessível (`aria-label` indicando adição/remoção/alteração sem depender apenas de cor).
  - `features/versions/ui/rollback-dialog/` (reutilizável ou irmão em `features/kie-engines/ui/kie-rollback-dialog/`): modal `role="dialog"` com focus trap, resumo do diff contra a versão atual, campo obrigatório `Motivo do rollback` e confirmação explícita.
  - `VersionHistoryTableComponent` e tabela de versões DMN: badge `Rollback de vK`, seletores de comparação (`Comparar A vs B`) e botão `Restaurar versão`.
- **Estados de UX:** `loading`, `empty` (motor com `< 2` versões e sem `DRAFT`), `error` (`ProblemDetail` RFC 9457) e banner `"Sem diferenças estruturais"`.

### 2.6 Requisitos Não Funcionais (Segurança, Performance, Observabilidade)
- **Segurança:** parser XML de diff DMN deve usar o mesmo hardening anti-XXE da `RN-014`; rollback registra `X-Actor-Id`/principal autenticado e `correlationId` em log estruturado e no snapshot.
- **Performance:** cálculo de diff em memória limitado a snapshots já validados (`<= 500` regras nativas / `<= 512 KB` XML DMN), com alvo `< 100 ms` p95 e proteção contra DoS em algoritmos de diff textual (limite máximo de linhas/tempo).
- **Observabilidade:** counter Micrometer `plataforma_decisao_rollbacks_total` (tags: `engineType`, `outcome`).

### 2.7 Decomposição em Tarefas Técnicas
- [ ] **Backend Domain/Application:** Criar `DecisionTableDiffCalculator` e value objects em `decision-core`; adicionar `rollbackOfVersion`/`rollbackReason` e casos de uso de diff/rollback para `NATIVE` e `APACHE_KIE_DMN` no `control-plane`; adicionar `ChangeApprovalGatePort` no-op por padrão.
- [ ] **Backend Adapters (Web/Mongo/Kafka):** Expor endpoints `GET .../versions/diff` e `POST .../versions/{v}/rollback`; estender documentos/mappers MongoDB e `operationType` em `idempotency_keys`; adicionar campos opcionais no payload Kafka existente; registrar métrica `plataforma_decisao_rollbacks_total`.
- [ ] **Frontend Angular:** Criar `VersionDiffViewerComponent`, diálogos de rollback, rotas `/versions/diff`, badges `Rollback de vK` e filtros de comparação nas telas de histórico nativo e DMN.
- [ ] **Testes Unitários / Mutação / Integração / E2E:** Testes unitários de diff (`BigDecimal`, fallback, XML DMN), PITest `>= 80%`, Testcontainers (`mongo:8` + `apache/kafka:4.2.2`) validando checksum idêntico `vN+1 == vK` e hot-reload real, Vitest/StrykerJS `>= 75%` e Playwright E2E cobrindo diff + rollback em 1 clique.
- [ ] **Documentação / ADR / Sync:** Atualizar `contratos-rest-control-plane.md`, promover `RN-019` para `ativa` e atualizar `CHANGELOG.md`.

---

## Camada 3 — Qualidade e Casos de Teste BDD (`garantir-qualidade`)

> *A ser preenchida pela habilidade `garantir-qualidade` (Modo 1: BDD) antes de mover a história para `refinadas/`.*

---

## Camada 4 — Registro de Entrega e Sincronização (`escrever-documentacao`)

> *A ser preenchida ao concluir implementação, testes e validação local.*
