---
tipo: catalogo-cenarios-qa
camada: docs-produto
projeto: plataforma-decisao
status: ativo
atualizado_em: 2026-12-30
epicos: [EP-001, EP-002, EP-003, EP-004, EP-005, EP-006, EP-007, EP-008, EP-009, EP-010, EP-011]
regras_negocio: [RN-001, RN-002, RN-003, RN-004, RN-005, RN-006, RN-007, RN-008, RN-009, RN-010, RN-011, RN-012, RN-013, RN-014, RN-015, RN-016, RN-017, RN-018, RN-019, RN-020, RN-021, RN-022, RN-023, RN-024, RN-025, RN-026, RN-027, RN-028, RN-029, RN-030, RN-031]
tags: [qa, catalogo-testes, backlog-qa, variacoes, testcontainers, playwright, bdd]
---

# Catálogo e Backlog de Cenários de Variação das Funcionalidades

Documento vivo de **consulta técnica** e **backlog rastreável de execução** com **39 cenários de variação (`VAR-01.1` a `VAR-08.4`)**, cobrindo as 8 capacidades da **Plataforma Interna de Decisão** (`EP-001` a `EP-011`, `US-001` a `US-035`, `RN-001` a `RN-031`).

---

## 1. Propósito e Uso como Consulta e Backlog

Enquanto a suíte [revalidacao-completa-sistema.md](./revalidacao-completa-sistema.md) exercita o caminho feliz linear de cada fase do sistema, este catálogo existe para **planejar, priorizar, instrumentalizar e auditar as variações** de cada funcionalidade: políticas alternativas, modos de operação, bordas numéricas/contratuais, bloqueios de segurança, *fallbacks*, concorrência e resiliência *offline*.

### Convenção de Status no Backlog

- `[ ]` **Pendente** — cenário especificado e aguardando instrumentalização/execução.
- `[~]` **Em construção** — teste em desenvolvimento ou validação parcial.
- `[x]` **Automatizado & Validado** — implementado, passando na suíte alvo e com evidência registrada (adicione o link da evidência ou do arquivo de teste na coluna `Suíte-Alvo`).

### Painel-Resumo por Capacidade (`11/39` automatizados)

| Grupo | Capacidade Funcional | Faixa de IDs | Qtd. | Progresso | Suítes-Alvo Planejadas / Demos Disponíveis |
| :---: | :--- | :--- | :---: | :---: | :--- |
| **1** | [Motores Nativos (`NATIVE`)](./funcionalidades/01-motores-nativos-tabelas-decisao.md) | `VAR-01.1`..`VAR-01.6` | `6` | `6/6` | [Demo Categoria 1](../demos-variacoes/categoria-1-nativo/README.md) (`demo-categoria-1-nativo.spec.ts`) · `VariacoesControlPlaneIT` |
| **2** | [Motores Padrão OMG DMN (`APACHE_KIE_DMN`)](./funcionalidades/02-motores-padrao-omg-dmn-apache-kie.md) | `VAR-02.1`..`VAR-02.5` | `5` | `5/5` | [Demo Categoria 2](../demos-variacoes/categoria-2-dmn/README.md) (`demo-categoria-2-dmn.spec.ts`) · `VariacoesControlPlaneIT`, `VariacoesExecutionPlaneIT`, `variacoes-portal.spec.ts` |
| **3** | [Simulação, Qualidade Preventiva e IA](./funcionalidades/03-simulacao-qualidade-preventiva-e-ia.md) | `VAR-03.1`..`VAR-03.6` | `6` | `0/6` | `VariacoesControlPlaneIT`, `variacoes-portal.spec.ts` |
| **4** | [Execução Distribuída, Gateway e Streaming](./funcionalidades/04-execucao-distribuida-gateway-e-streaming.md) | `VAR-04.1`..`VAR-04.5` | `5` | `0/5` | `VariacoesExecutionPlaneIT`, `VariacoesDecisionGatewayIT` |
| **5** | [Decision Intelligence Híbrida e Experimentação](./funcionalidades/05-decision-intelligence-hibrida-e-experimentacao.md) | `VAR-05.1`..`VAR-05.5` | `5` | `0/5` | `VariacoesControlPlaneIT`, `VariacoesExecutionPlaneIT` |
| **6** | [Auditoria LGPD, Trace e Decision Analytics](./funcionalidades/06-auditoria-lgpd-trace-e-decision-analytics.md) | `VAR-06.1`..`VAR-06.3` | `3` | `0/3` | `VariacoesControlPlaneIT`, `VariacoesExecutionPlaneIT` |
| **7** | [Governança, Multi-Tenancy, Promoção e GitOps](./funcionalidades/07-governanca-multitenancy-promocao-e-gitops.md) | `VAR-07.1`..`VAR-07.5` | `5` | `0/5` | `VariacoesControlPlaneIT`, `VariacoesExecutionPlaneIT` |
| **8** | [Operação, Observabilidade e Continuidade K8s](./funcionalidades/08-operacao-observabilidade-e-continuidade-k8s.md) | `VAR-08.1`..`VAR-08.4` | `4` | `0/4` | `VariacoesControlPlaneIT`, `VariacoesExecutionPlaneIT`, `variacoes-portal.spec.ts` |
| — | **Total Consolidado** | **`VAR-01.1`..`VAR-08.4`** | **`39`** | **`11/39`** | **2 demos ao vivo + 4 suítes planejadas** |

---

## 2. Arquitetura Planejada de Instrumentalização e Evidências

```mermaid
flowchart LR
    Orq["Orquestrador PS1<br/>executar-variacoes-funcionalidades.ps1<br/>(-Grupo 1..8 | -Cenario VAR-XX.Y)"] --> ITCP["VariacoesControlPlaneIT.java<br/>(Testcontainers Mongo 8 + Kafka 4.2.2)"]
    Orq --> ITEP["VariacoesExecutionPlaneIT.java<br/>(Runtimes Nativo/DMN + Stub HTTP)"]
    Orq --> ITGW["VariacoesDecisionGatewayIT.java<br/>(Gateway :8088 · CB / RL / Timeout)"]
    Orq --> E2E["variacoes-portal.spec.ts<br/>(Playwright Chromium)"]
    ITCP --> Rec["VariationEvidenceRecorder<br/>(ID, status, HTTP/ProblemDetail, ms)"]
    ITEP --> Rec
    ITGW --> Rec
    E2E --> Rec
    Rec --> Out["evidencias-revalidacao/variacoes-&lt;ts&gt;/<br/>relatorio-variacoes.md · variacoes.json"]
```

### Opções de Execução Disponíveis — Demos de Conferência ao Vivo

Índice geral das demos: [demos-variacoes/README.md](../demos-variacoes/README.md).

As categorias **1** e **2** já possuem demos executáveis ponta a ponta contra a stack local real (`MongoDB 8`, `Apache Kafka 4.2.2 KRaft`, `control-plane :8080`, runtimes isolados e `Portal Angular :4200` com Playwright Chromium), gerando relatórios `.md`/`.json`, screenshots PNG e vídeo `.webm` em `evidencias-demo/categoria-{1|2}-<timestamp>/`.

| Categoria | Cenários | Guia e Spec | Script de Execução | Portas Usadas |
| :---: | :--- | :--- | :--- | :--- |
| **1 — Nativo (`NATIVE`)** | `VAR-01.1`..`VAR-01.6` | [Guia](../demos-variacoes/categoria-1-nativo/README.md) · [`demo-categoria-1-nativo.spec.ts`](../apps/frontend/e2e-suite/demo-categoria-1-nativo.spec.ts) | `demos-variacoes/categoria-1-nativo/executar-demo-categoria-1.ps1` | `:8080`, `:8081`, `:4200` |
| **2 — Apache KIE DMN** | `VAR-02.1`..`VAR-02.5` | [Guia](../demos-variacoes/categoria-2-dmn/README.md) · [`demo-categoria-2-dmn.spec.ts`](../apps/frontend/e2e-suite/demo-categoria-2-dmn.spec.ts) | `demos-variacoes/categoria-2-dmn/executar-demo-categoria-2.ps1` | `:8080`, `:8081`, `:8091`, `:8092`, `:4200` |

```powershell
# Categoria 1 — Motores Nativos (VAR-01.1..VAR-01.6)
# Conferência interativa (abre navegador e pergunta 'parar' ou 'manter')
powershell -NoProfile -ExecutionPolicy Bypass -File "Produtos/plataforma-decisao/demos-variacoes/categoria-1-nativo/executar-demo-categoria-1.ps1"
# Mantém serviços no ar para exploração manual
powershell -NoProfile -ExecutionPolicy Bypass -File "Produtos/plataforma-decisao/demos-variacoes/categoria-1-nativo/executar-demo-categoria-1.ps1" -ManterNoAr
# Execução automatizada de regressão com teardown completo
powershell -NoProfile -ExecutionPolicy Bypass -File "Produtos/plataforma-decisao/demos-variacoes/categoria-1-nativo/executar-demo-categoria-1.ps1" -Regressao

# Categoria 2 — Motores Apache KIE DMN (VAR-02.1..VAR-02.5)
# Conferência interativa (abre navegador e pergunta 'parar' ou 'manter')
powershell -NoProfile -ExecutionPolicy Bypass -File "Produtos/plataforma-decisao/demos-variacoes/categoria-2-dmn/executar-demo-categoria-2.ps1"
# Mantém serviços no ar para exploração manual
powershell -NoProfile -ExecutionPolicy Bypass -File "Produtos/plataforma-decisao/demos-variacoes/categoria-2-dmn/executar-demo-categoria-2.ps1" -ManterNoAr
# Execução automatizada de regressão com teardown completo
powershell -NoProfile -ExecutionPolicy Bypass -File "Produtos/plataforma-decisao/demos-variacoes/categoria-2-dmn/executar-demo-categoria-2.ps1" -Regressao
```

### Diretrizes Técnicas para Instrumentalização

1. **Infraestrutura real (sem mocks de banco/broker):** usar `Testcontainers` com `mongo:8` e `apache/kafka:4.2.2` (`@ServiceConnection`) e `HttpServer`/stub local para APIs externas e provedor LLM.
2. **Sincronismo determinístico (zero `Thread.sleep`):** utilizar **Awaitility** nos testes Java e auto-waiting assertions do **Playwright** no E2E.
3. **Isolamento total entre execuções:** gerar `runId`/`tenantId`/`engineKey` únicos por execução para permitir reexecução idempotente.
4. **Asserções de contrato e segurança:** validar explicitamente status HTTP, `ProblemDetail.code` (RFC 9457), `X-Correlation-Id`, hashes SHA-256 e ausência de vazamento de PII nos payloads/logs.
5. **Relatório estruturado por variação:** cada execução consolidada deve emitir `relatorio-variacoes.md` e `variacoes.json` em `evidencias-revalidacao/variacoes-<timestamp>/` (pasta ignorada no Git).

---

## 3. Catálogo e Backlog de Cenários por Capacidade (`VAR-01.1` a `VAR-08.4`)

### 3.1 Motores Nativos de Tabelas de Decisão (`NATIVE`)

Referência detalhada: [01-motores-nativos-tabelas-decisao.md](./funcionalidades/01-motores-nativos-tabelas-decisao.md).

| Backlog | ID | Variação Testada | Entrada / Gatilho Técnico | Asserções e Resultado Esperado | Regras / Histórias | Suíte-Alvo |
| :---: | :--- | :--- | :--- | :--- | :--- | :--- |
| `[x]` | `VAR-01.1` | Todos os tipos e operadores + escala `BigDecimal` | Regras combinando `STRING` (`IN`, `CONTAINS`), `NUMBER` (`500.0` vs `500.000`), `BOOLEAN` e `LIST`; tentativa com operador incompatível | `200 OK` na avaliação com igualdade exata via `BigDecimal.compareTo == 0`; `422 INVALID_OPERATOR_FOR_TYPE` para operador incompatível | `RN-012` · `US-002`, `US-003` | [Demo Cat. 1](../demos-variacoes/categoria-1-nativo/README.md) · `VariacoesControlPlaneIT` |
| `[x]` | `VAR-01.2` | *Hit Policy* `FIRST` vs `PRIORITY` (empate + regra desabilitada) | 3 regras satisfeitas simultaneamente (com empate de `priority`) + 1 regra `enabled = false` | `FIRST` retorna menor `order`; `PRIORITY` retorna maior `priority` e desempata por menor `order`; regra desabilitada aparece com trace `SKIPPED_DISABLED` | `RN-005` · `US-002`, `US-003`, `US-005` | [Demo Cat. 1](../demos-variacoes/categoria-1-nativo/README.md) · `VariacoesControlPlaneIT` |
| `[x]` | `VAR-01.3` | Campo opcional ausente/`null`, *Fallback* vs sem *Match* | Campo `required = false` omitido em condição `NOT_EQUALS`; tabela com linha *fallback* vs sem *fallback* | Condição opcional ausente avalia `false`; com *fallback* retorna `fallbackApplied = true`; sem *fallback* retorna `200 OK`, `matched = false` e `defaultOutput` | `RN-004`, `RN-009` · `US-002`, `US-003`, `US-005` | [Demo Cat. 1](../demos-variacoes/categoria-1-nativo/README.md) · `VariacoesControlPlaneIT` |
| `[x]` | `VAR-01.4` | Proteção de contrato com rascunho ativo e lock otimista | `PUT /api/v1/engines/{key}` alterando tipo/removendo campo usado no `DRAFT` vs campo livre vs `@Version` desatualizada | `409 RN-011` para campo referenciado no `DRAFT`; `200 OK` para campo não utilizado; `409 OPTIMISTIC_LOCK_CONFLICT` para `@Version` antiga | `RN-001`, `RN-002`, `RN-011` · `US-001`, `US-002` | [Demo Cat. 1](../demos-variacoes/categoria-1-nativo/README.md) · `VariacoesControlPlaneIT` |
| `[x]` | `VAR-01.5` | Idempotência de publicação e imutabilidade de snapshots | Replay `POST /publish` com mesma `Idempotency-Key` (payload igual vs divergente) e `PUT`/`PATCH`/`DELETE /versions/1` | Replay idêntico `200 OK` sem criar `v2`; payload divergente `409 IDEMPOTENCY_CONFLICT`; mutações em versão publicada retornam `405 METHOD_NOT_ALLOWED` | `RN-006` · `US-004` | [Demo Cat. 1](../demos-variacoes/categoria-1-nativo/README.md) · `VariacoesControlPlaneIT` |
| `[x]` | `VAR-01.6` | Diff estrutural (`DRAFT` vs `vN`) e Rollback válido vs redundante | `GET /versions/diff?from=1&to=DRAFT`; `POST /versions/{atual}/rollback` vs `POST /versions/1/rollback` | Diff lista mudanças de contrato e regras; rollback para versão ativa retorna `422 ROLLBACK_SAME_VERSION`; rollback para `v1` cria `vN+1` com `rollbackOfVersion = 1` e mesmo SHA-256 | `RN-019` · `US-018` | [Demo Cat. 1](../demos-variacoes/categoria-1-nativo/README.md) · `VariacoesControlPlaneIT` |

### 3.2 Motores Padrão OMG DMN com Apache KIE (`APACHE_KIE_DMN`)

Referência detalhada: [02-motores-padrao-omg-dmn-apache-kie.md](./funcionalidades/02-motores-padrao-omg-dmn-apache-kie.md).

| Backlog | ID | Variação Testada | Entrada / Gatilho Técnico | Asserções e Resultado Esperado | Regras / Histórias | Suíte-Alvo |
| :---: | :--- | :--- | :--- | :--- | :--- | :--- |
| `[x]` | `VAR-02.1` | Coexistência do mesmo `engineKey` em `NATIVE` e `APACHE_KIE_DMN` | Cadastro, publicação e heartbeat usando a mesma chave nos dois domínios | Zero colisão em MongoDB, Kafka e `/api/v1/topology` via chave composta `(tenantId, engineType, engineKey)` | `RN-013`, `RN-016` · `US-009`, `US-014` | [Demo Cat. 2](../demos-variacoes/categoria-2-dmn/README.md) · `VariacoesControlPlaneIT` |
| `[x]` | `VAR-02.2` | DRD multi-nó + Scorecard `COLLECT SUM` + `decisionNames` | Modelo DMN com decisões encadeadas e `COLLECT SUM`, avaliado completo vs filtrando `decisionNames[]` | Execução completa calcula todo o grafo com precisão `BigDecimal`/temporais ISO; parcial avalia apenas decisões solicitadas e dependências | `RN-014`, `RN-015` · `US-011`, `US-013`, `US-015` | [Demo Cat. 2](../demos-variacoes/categoria-2-dmn/README.md) · `VariacoesExecutionPlaneIT` |
| `[x]` | `VAR-02.3` | Variações de hardening XML DMN | `PUT /api/v1/kie-engines/{key}/draft` com XML `> 512 KB`, com `<!DOCTYPE`/`<!ENTITY` e com FEEL inválido / sem `<decision>` | `400 DMN_PAYLOAD_TOO_LARGE`, `400 DMN_SECURITY_VIOLATION` e `422 INVALID_DMN_MODEL`, preservando o rascunho anterior | `RN-014` · `US-010`, `US-012` | [Demo Cat. 2](../demos-variacoes/categoria-2-dmn/README.md) · `VariacoesControlPlaneIT` |
| `[x]` | `VAR-02.4` | Diff XML/estrutural DMN e Rollback pré-compilado | `GET /kie-engines/{key}/versions/diff` e `POST .../versions/1/rollback` consumido pelo `kie-engine-runtime` | Diff expõe decisões/entradas e patch XML; runtime pré-compila `vN+1` fora do caminho síncrono (`compilationTimeMs > 0`) | `RN-015`, `RN-019` · `US-013`, `US-018` | [Demo Cat. 2](../demos-variacoes/categoria-2-dmn/README.md) · `VariacoesControlPlaneIT` + `VariacoesExecutionPlaneIT` |
| `[x]` | `VAR-02.5` | Editor Visual DMN editável vs Gaveta *Read-Only* | Alternância Diagrama ↔ XML em `/editor` vs abertura da gaveta de versão publicada em `/versions` | Sincronização bidirecional na autoria e modo estritamente somente leitura (`[readOnly]="true"`) na inspeção de versão publicada | `RN-006`, `RN-014` · `US-010`, `US-012` | [Demo Cat. 2](../demos-variacoes/categoria-2-dmn/README.md) · `variacoes-portal.spec.ts` |

### 3.3 Simulação, Qualidade Preventiva e Inteligência de Autoria

Referência detalhada: [03-simulacao-qualidade-preventiva-e-ia.md](./funcionalidades/03-simulacao-qualidade-preventiva-e-ia.md).

| Backlog | ID | Variação Testada | Entrada / Gatilho Técnico | Asserções e Resultado Esperado | Regras / Histórias | Suíte-Alvo |
| :---: | :--- | :--- | :--- | :--- | :--- | :--- |
| `[ ]` | `VAR-03.1` | Sandbox `DRAFT` vs `PUBLISHED` específico e isolamento produtivo | Simulação do mesmo payload contra `DRAFT` alterado, `PUBLISHED v1` e `PUBLISHED` sem versão publicada | Resultados distintos conforme alvo (`404` sem publicação), sem incrementar `executionsLastMinute` nem gravar em `decision_audit_logs` | `RN-004`, `RN-017` · `US-003`, `US-011`, `US-016` | `VariacoesControlPlaneIT` + `variacoes-portal.spec.ts` |
| `[ ]` | `VAR-03.2` | Contrafactual determinístico — 1 vs 2 campos e meta inatingível | `POST .../sandbox/counterfactual` variando 1 campo, 2 campos combinados e faixa restrita impossível | Retorna menor distância L1 (`achieved = true`) nos dois primeiros e `achieved = false` determinístico quando a meta é inatingível | `RN-030` · `US-029` | `VariacoesControlPlaneIT` + `variacoes-portal.spec.ts` |
| `[ ]` | `VAR-03.3` | Assistente de IA — Sanitização PII, validação e *Rate Limit* | Chamadas a `/ai/generate-draft` (com stub LLM local) contendo CPF/CNPJ/e-mail/telefone, retorno inválido da IA e rajada acima da cota | PII substituída por `[REDACTED_*]` na chamada externa e em `ai_authoring_audit`; sugestão inválida sinalizada/bloqueada; excesso retorna `429 AI_RATE_LIMIT_EXCEEDED` | `RN-030` · `US-029` | `VariacoesControlPlaneIT` |
| `[ ]` | `VAR-03.4` | Análise Estática — Modo consultivo vs Gate `blockOnErrors = true` | Tabela contendo `GAP`, `OVERLAP`, `UNREACHABLE_RULE` e `REDUNDANT_CONDITION` com `blockOnErrors = false` vs `true` | Relatório aponta os 4 tipos de achado; permite publicar com `false` e bloqueia com `422 STATIC_ANALYSIS_BLOCKED` quando `true` | `RN-020` · `US-019` | `VariacoesControlPlaneIT` |
| `[ ]` | `VAR-03.5` | Suíte de Regressão — Importação (`.json`/`.csv`/`.scesim`) e invalidação | Importação multi-formato, execução `100% PASSED`, edição do `DRAFT` e tentativa de `POST /publish` com gate ativo | Publicação bloqueada com `422 REGRESSION_GATE_FAILED` por defasagem de versão/checksum até nova execução aprovada | `RN-021` · `US-020` | `VariacoesControlPlaneIT` |
| `[ ]` | `VAR-03.6` | Backtesting *What-If* — `UPLOAD_CSV` vs `AUDIT_SAMPLE`, limites e *CSV Injection* | Comparação em lote via CSV e via amostras de auditoria; célula `=CMD(...)` no export; upload acima do limite de linhas | `transitionMatrix` exata nos dois modos; export CSV neutraliza fórmulas perigosas; excesso de linhas retorna `422 BACKTEST_ROW_LIMIT_EXCEEDED` | `RN-024` · `US-023` | `VariacoesControlPlaneIT` |

### 3.4 Execução Distribuída, Gateway Central e Streaming Assíncrono

Referência detalhada: [04-execucao-distribuida-gateway-e-streaming.md](./funcionalidades/04-execucao-distribuida-gateway-e-streaming.md).

| Backlog | ID | Variação Testada | Entrada / Gatilho Técnico | Asserções e Resultado Esperado | Regras / Histórias | Suíte-Alvo |
| :---: | :--- | :--- | :--- | :--- | :--- | :--- |
| `[ ]` | `VAR-04.1` | Prontidão, *fan-out*, DLT e autonomia *offline* | Chamada pré-snapshot; publicação `v1`→`v2`; evento de outro motor, versão antiga e SHA corrompido; parada do Control Plane | `503 ENGINE_NOT_READY` inicial → hot-reload `v2` nas réplicas → corrompido vai para `-dlt` sem derrubar `v2` → `200 OK` com Control Plane offline | `RN-007`, `RN-008`, `RN-015` · `US-005`, `US-013` | `VariacoesExecutionPlaneIT` |
| `[ ]` | `VAR-04.2` | Limites de payload (`64 KB`) e violação contratual na avaliação | `POST /api/v1/evaluate` acima de `65.536` bytes (*Content-Length* e *chunked*) e payload sem campo obrigatório | `400 VALIDATION_ERROR` acima de `64 KB` e `422 INVALID_EVALUATION_INPUT` com erros detalhados por campo | `RN-012` · `US-005`, `US-013` | `VariacoesExecutionPlaneIT` |
| `[ ]` | `VAR-04.3` | Decision Gateway — Rotas estáticas vs DNS K8s e headers | `POST /api/v1/gateway/evaluate/{type}/{key}` para rota mapeada, convenção DNS K8s e motor sem rota | Propaga `X-Correlation-Id`, estampa `X-Gateway-Target-Engine` e retorna `404 GATEWAY_ROUTE_NOT_FOUND` para motor inexistente | `RN-026` · `US-025` | `VariacoesDecisionGatewayIT` |
| `[ ]` | `VAR-04.4` | Decision Gateway — *Circuit Breaker*, *Rate Limiter* e Timeout isolados | Falhas consecutivas no motor A, rajada acima do RPS no motor B, atraso `> timeout` e payload `> 64 KB`, com motor C saudável | Motor A `503 CIRCUIT_OPEN` (e recuperação `HALF_OPEN`→`CLOSED`), Motor B `429 RATE_LIMITED`, timeout `504 GATEWAY_TIMEOUT`, `413 PAYLOAD_TOO_LARGE` e Motor C `200 OK` | `RN-026` · `US-025` | `VariacoesDecisionGatewayIT` |
| `[ ]` | `VAR-04.5` | Streaming Assíncrono Kafka — *Competing Consumers*, dedup e *Allowlist* | Mensagens em `decisions.input.v1` com `eventId` inédito, `eventId` repetido e `replyTopic` fora da allowlist | Publica em `decisions.evaluated.v1` uma única vez, descarta duplicata no cache TTL e rejeita `replyTopic` não autorizado | `RN-026` · `US-025`, `US-031` | `VariacoesExecutionPlaneIT` |

### 3.5 Decision Intelligence Híbrida (Conectores, ML e Experimentação)

Referência detalhada: [05-decision-intelligence-hibrida-e-experimentacao.md](./funcionalidades/05-decision-intelligence-hibrida-e-experimentacao.md).

| Backlog | ID | Variação Testada | Entrada / Gatilho Técnico | Asserções e Resultado Esperado | Regras / Histórias | Suíte-Alvo |
| :---: | :--- | :--- | :--- | :--- | :--- | :--- |
| `[ ]` | `VAR-05.1` | Conectores Anti-SSRF — Matriz de vetores bloqueados | URLs HTTP não-locais, IP privado/loopback/metadata (`169.254.169.254`), host fora da allowlist, redirect `302` e `DELETE` em uso | `422 SSRF_POLICY_VIOLATION` para vetores inseguros, bloqueio de redirect (`Redirect.NEVER`) e `409 CONNECTOR_IN_USE` na exclusão | `RN-028` · `US-027` | `VariacoesControlPlaneIT` + `VariacoesExecutionPlaneIT` |
| `[ ]` | `VAR-05.2` | Enriquecimento — *Skip-if-Present*, Cache e `FAIL_OPEN` vs `FAIL_CLOSED` | Input já preenchido; 2 chamadas seguidas (cache hit) + update de `configVersion`; queda da API externa nos dois modos | *Skip-if-present* faz `0` chamadas HTTP; cache evita 2ª chamada até mudar `configVersion`; falha gera `enrichmentWarnings[]` (`FAIL_OPEN_DEFAULT`) ou `503 ENRICHMENT_UNAVAILABLE` (`FAIL_CLOSED`) | `RN-028` · `US-027` | `VariacoesExecutionPlaneIT` |
| `[ ]` | `VAR-05.3` | Modelos ML Pure-Java — `ONNX` vs `PMML` e `failClosed` vs `failOpen` | Inferência `ONNX` em `NATIVE` e `PMML`+`ONNX` em `APACHE_KIE_DMN`; vínculo `PMML` em `NATIVE`; artefato ausente nos dois modos | `appliedModels[]` com latência/versão; `422 INVALID_ML_BINDING` para `PMML` em `NATIVE`; `503 ML_MODEL_NOT_READY` (`failClosed = true`) vs `200 OK` com `fallbackUsed = true` (`failClosed = false`) | `RN-029` · `US-028` | `VariacoesExecutionPlaneIT` |
| `[ ]` | `VAR-05.4` | Pipeline híbrido encadeado (`Conector HTTP → Modelo ML → Regra`) | Requisição sem atributo externo → conector busca valor → modelo `ONNX` calcula score → tabela de decisão aprova/nega | Decisão final reflete o score calculado sobre o dado enriquecido em uma única chamada `POST /api/v1/evaluate` | `RN-028`, `RN-029` · `US-027`, `US-028` | `VariacoesExecutionPlaneIT` |
| `[ ]` | `VAR-05.5` | Experimentos — `SHADOW` vs `SPLIT` determinístico e promoção `vN+1` | Execuções `SHADOW` (com divergência) vs `SPLIT` (mesma `routingKey` repetida + `PATCH` de `%` + publish direto + `promote`) | `SHADOW` retorna sempre `CHAMPION`, grava `shadow_comparisons` e não soma em `executionsLastMinute`; `SPLIT` é determinístico por `routingKey`, bloqueia publish (`409 ACTIVE_EXPERIMENT_CONFLICT`) e promove gerando `vN+1` | `RN-023` · `US-022` | `VariacoesControlPlaneIT` + `VariacoesExecutionPlaneIT` |

### 3.6 Auditoria LGPD, Explicabilidade Individual e Decision Analytics

Referência detalhada: [06-auditoria-lgpd-trace-e-decision-analytics.md](./funcionalidades/06-auditoria-lgpd-trace-e-decision-analytics.md).

| Backlog | ID | Variação Testada | Entrada / Gatilho Técnico | Asserções e Resultado Esperado | Regras / Histórias | Suíte-Alvo |
| :---: | :--- | :--- | :--- | :--- | :--- | :--- |
| `[ ]` | `VAR-06.1` | Mascaramento LGPD (`REDACT` vs `SHA256_HASH`) e limites de consulta | Avaliações com campos `pii = true` / `maskedFields` aninhados nos dois modos + busca `/audit/decisions` com janela `> 31` dias | Evento Kafka e MongoDB contêm apenas `"***"` (`REDACT`) ou hash salgado determinístico (`SHA256_HASH`), `trace[]` completo por `decisionId` e `400 INVALID_AUDIT_QUERY` acima de `31` dias | `RN-025` · `US-024` | `VariacoesControlPlaneIT` + `VariacoesExecutionPlaneIT` |
| `[ ]` | `VAR-06.2` | Analytics — *Hit-Rate*, Regras Mortas, exclusão `SHADOW` e `__OTHER__` | Lote de eventos `CHAMPION`/`CHALLENGER` + eventos `SHADOW` + mais de `50` categorias distintas de saída | `SHADOW` excluído dos totais produtivos; regras sem disparo listadas em `/dead-rules`; categorias acima de `50` consolidadas em `__OTHER__` | `RN-027` · `US-026` | `VariacoesControlPlaneIT` |
| `[ ]` | `VAR-06.3` | Detecção de *Decision Drift* — Bloqueio PII, `minSamples` e `acknowledge` | `driftPolicy` apontando para campo PII; tráfego `< minSamples`; desvio `> maxDeltaPercent` acima de `minSamples` + 2x `acknowledge` | `422 INVALID_DRIFT_POLICY` para campo PII; zero alerta abaixo de `minSamples`; alerta `OPEN` criado → `200 ACKNOWLEDGED` no 1º ack e `409 INVALID_STATE` no 2º | `RN-027` · `US-026` | `VariacoesControlPlaneIT` |

### 3.7 Governança Corporativa, Multi-Tenancy, Promoção e GitOps

Referência detalhada: [07-governanca-multitenancy-promocao-e-gitops.md](./funcionalidades/07-governanca-multitenancy-promocao-e-gitops.md).

| Backlog | ID | Variação Testada | Entrada / Gatilho Técnico | Asserções e Resultado Esperado | Regras / Histórias | Suíte-Alvo |
| :---: | :--- | :--- | :--- | :--- | :--- | :--- |
| `[ ]` | `VAR-07.1` | OIDC/JWT, Matriz RBAC (`401`/`403`) e `ProdSecurityGuard` | Com `app.security.enabled = true`: sem JWT, `VIEWER` tentando escrita, `AUTHOR` tentando aprovar, `X-Actor-Id` forjado; boot `prod` com security `false` | `401` sem token, `403 FORBIDDEN` por papel insuficiente, identidade extraída exclusivamente do JWT e *fail-fast* `IllegalStateException` no `ProdSecurityGuard` | `RN-022` · `US-021` | `VariacoesControlPlaneIT` |
| `[ ]` | `VAR-07.2` | Ciclo completo de Solicitações 4-Olhos (*Maker-Checker*) | Autoaprovação (mesmo usuário com `ADMIN`), edição do `DRAFT` após abrir CR (`stale`), rejeição, cancelamento e aprovação válida | `403 SELF_APPROVAL_FORBIDDEN`, `409 CHANGE_REQUEST_STALE` após edição concorrente, rejeição/cancelamento auditados e aprovação válida gravando `approvedBy` | `RN-022` · `US-021` | `VariacoesControlPlaneIT` |
| `[ ]` | `VAR-07.3` | Isolamento Multi-Tenant *Fail-Closed* e proteção do `"default"` | JWT sem permissão para `X-Tenant-Id: tenant-b`, leitura cross-tenant, tentativa de desativar `"default"` e filtro Kafka no runtime | `403 TENANT_ACCESS_DENIED` (*fail-closed*), `404` cross-tenant, bloqueio ao desativar `"default"` e runtime ignorando eventos de outro tenant | `RN-031` · `US-030` | `VariacoesControlPlaneIT` + `VariacoesExecutionPlaneIT` |
| `[ ]` | `VAR-07.4` | Promoção Multi-Ambiente (`Ed25519` vs `HMAC`) e dependências | Importação `AS_DRAFT` e `PROMOTE` (com 4-olhos) vs assinatura inválida, checksum adulterado e dependência ausente no destino | `201`/`202` quando íntegro e com dependências; `422 SIGNATURE_INVALID`, `422 CHECKSUM_MISMATCH` e `422 MISSING_BUNDLE_DEPENDENCY` nas violações | `RN-031` · `US-030` | `VariacoesControlPlaneIT` |
| `[ ]` | `VAR-07.5` | Webhooks GitOps — Anti-SSRF, HMAC constant-time e idempotência `commitSha` | Config com URL privada; webhook com assinatura inválida, assinatura válida (1ª vez e replay do mesmo `commitSha`) e `autoCreateChangeRequest = true` | `422` na URL privada, `401 INVALID_WEBHOOK_SIGNATURE`, `202 APPLIED` (como `DRAFT`/`ChangeRequest`, nunca sobrescrevendo `PUBLISHED`) e `202 DUPLICATE_IGNORED` no replay | `RN-006`, `RN-031` · `US-030` | `VariacoesControlPlaneIT` |

### 3.8 Operação por Tarefa, Observabilidade e Continuidade Kubernetes Multi-Nó

Referência detalhada: [08-operacao-observabilidade-e-continuidade-k8s.md](./funcionalidades/08-operacao-observabilidade-e-continuidade-k8s.md).

| Backlog | ID | Variação Testada | Entrada / Gatilho Técnico | Asserções e Resultado Esperado | Regras / Histórias | Suíte-Alvo |
| :---: | :--- | :--- | :--- | :--- | :--- | :--- |
| `[ ]` | `VAR-08.1` | Topologia — `ONLINE`/`OFFLINE`/`DEFASADA` e `SHUTDOWN` monotônico | Heartbeat ativo → nova versão publicada → expiração de `30s` → `SHUTDOWN` pontual vs `SHUTDOWN` atrasado após reinício | Calcula `DEFASADA` antes do reload, zera `executionsLastMinute` quando `OFFLINE`, remove instância em `SHUTDOWN` válido e ignora `SHUTDOWN` antigo | `RN-010`, `RN-016`, `RN-017`, `RN-018` · `US-006`, `US-014`, `US-016`, `US-017` | `VariacoesControlPlaneIT` |
| `[ ]` | `VAR-08.2` | Probes K8s (`liveness` vs `readiness`) e Outbox Lease concorrente | Consulta a `/actuator/health/liveness` e `/readiness` com `APP_READINESS_REQUIRE_SNAPSHOT = true` pré/pós-carga; 2 workers disputando o mesmo Outbox `PENDING` | `liveness = 200 UP` sempre; `readiness = 503` pré-snapshot e `200 UP` pós-snapshot; `findAndModify` (`claimUntil`) garante envio único sem duplicata | `RN-018` · `US-017` | `VariacoesControlPlaneIT` + `VariacoesExecutionPlaneIT` |
| `[ ]` | `VAR-08.3` | Portal por Tarefa — Seletor de Tenant, filtros URL e recortes HTTP/Kafka | Navegação em `/overview` (incidente duplo offline+defasado), troca de tenant no topo e `/topology?problemas=true&canal=KAFKA` | Prioriza incidentes sem dupla contagem, descarta dados do tenant anterior ao alternar contexto e reordena rodada pelo `p95` do canal selecionado | `US-032`, `US-034`, `US-035` | `variacoes-portal.spec.ts` |
| `[ ]` | `VAR-08.4` | Continuidade (`/continuity`) e Leitor Local de Evidências (`/evidence`) | Exibição de nós distintos em `/continuity`; seleção em `/evidence` de `continuidade.json` válido vs JSON inválido vs arquivo `> 2 MB` | Renderiza réplicas/nós corretamente; lê relatório válido localmente sem chamadas HTTP de upload; rejeita malformado ou `> 2 MB` com erro claro | `US-033`, `US-035` | `variacoes-portal.spec.ts` |

---

## 4. Matriz de Consulta Cruzada (`RN-001`..`RN-031` e `US-031`..`US-035` × `VAR-*`)

| Regra / Bloco | Cenários Vinculados |
| :--- | :--- |
| `RN-001` | `VAR-01.4` |
| `RN-002` | `VAR-01.4` |
| `RN-003` | `VAR-01.1`, `VAR-01.4`, `VAR-05.2` *(cobertura contratual `DRAFT`/enriquecimento)* |
| `RN-004` | `VAR-01.3`, `VAR-03.1` |
| `RN-005` | `VAR-01.2` |
| `RN-006` | `VAR-01.5`, `VAR-02.5`, `VAR-07.5` |
| `RN-007` | `VAR-04.1` |
| `RN-008` | `VAR-04.1`, `VAR-05.2`, `VAR-05.3` |
| `RN-009` | `VAR-01.3` |
| `RN-010` | `VAR-08.1` |
| `RN-011` | `VAR-01.4` |
| `RN-012` | `VAR-01.1`, `VAR-04.2` |
| `RN-013` | `VAR-02.1` |
| `RN-014` | `VAR-02.2`, `VAR-02.3`, `VAR-02.5` |
| `RN-015` | `VAR-02.2`, `VAR-02.4`, `VAR-04.1` |
| `RN-016` | `VAR-02.1`, `VAR-08.1` |
| `RN-017` | `VAR-03.1`, `VAR-05.5`, `VAR-08.1` |
| `RN-018` | `VAR-08.1`, `VAR-08.2` |
| `RN-019` | `VAR-01.6`, `VAR-02.4` |
| `RN-020` | `VAR-03.4` |
| `RN-021` | `VAR-03.5` |
| `RN-022` | `VAR-07.1`, `VAR-07.2` |
| `RN-023` | `VAR-05.5` |
| `RN-024` | `VAR-03.6` |
| `RN-025` | `VAR-06.1` |
| `RN-026` | `VAR-04.3`, `VAR-04.4`, `VAR-04.5` |
| `RN-027` | `VAR-06.2`, `VAR-06.3` |
| `RN-028` | `VAR-05.1`, `VAR-05.2`, `VAR-05.4` |
| `RN-029` | `VAR-05.3`, `VAR-05.4` |
| `RN-030` | `VAR-03.2`, `VAR-03.3` |
| `RN-031` | `VAR-07.3`, `VAR-07.4`, `VAR-07.5` |
| `US-031`..`US-035` | `VAR-04.5`, `VAR-08.3`, `VAR-08.4` |

---

## Referências Relacionadas

- **Demos de Conferência de Variações:** [demos-variacoes/README.md](../demos-variacoes/README.md) ([Categoria 1 — Nativo](../demos-variacoes/categoria-1-nativo/README.md) · [Categoria 2 — Apache KIE DMN](../demos-variacoes/categoria-2-dmn/README.md))
- **README Principal:** [README.md](../README.md)
- **Catálogo de Regras de Negócio:** [regras-negocio.md](../contexto/regras-negocio.md)
- **Revalidação Linear (Caminho Feliz):** [revalidacao-completa-sistema.md](./revalidacao-completa-sistema.md)
- **Estratégia Global de Testes:** [estrategia-testes.md](../../../vault/04-qualidade/estrategia-testes.md)
