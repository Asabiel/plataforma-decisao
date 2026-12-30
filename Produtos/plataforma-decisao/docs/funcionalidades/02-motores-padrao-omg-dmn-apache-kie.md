---
tipo: documentacao-capacidade
camada: docs-produto
projeto: plataforma-decisao
status: ativo
atualizado_em: 2026-12-30
epicos: [EP-003, EP-006]
historias: [US-009, US-010, US-011, US-012, US-013, US-014, US-015, US-018]
regras_negocio: [RN-001, RN-006, RN-007, RN-008, RN-013, RN-014, RN-015, RN-016, RN-019]
adrs: [ADR-0001, ADR-0003, ADR-0004, ADR-0012]
tags: [funcionalidades, apache-kie, dmn, feel, drd, scorecard, xxe, kie-engine-runtime]
---

# 2. Motores Padrão OMG DMN com Apache KIE (`APACHE_KIE_DMN`)

---

## 1. Visão Geral e Escopo da Capacidade

A capacidade **Apache KIE DMN (`APACHE_KIE_DMN`)** adiciona suporte completo ao padrão aberto **OMG DMN 1.3–1.5** — incluindo **DRDs** (*Decision Requirements Diagrams*), expressões **FEEL** e *Scorecards* com política `COLLECT SUM` — mantendo **segregação estrutural e cognitiva total** em relação aos motores nativos (`RN-013`).

- **Personas atendidas:** Analista de Regras de Negócio familiarizado com DMN (`PER-01`), Engenheiro de Plataforma / SRE (`PER-02`) e Auditor / Governança (`PER-03`).
- **Estratégia técnica (`ADR-0003`):** a biblioteca pura **`org.kie:kie-dmn-core:10.2.0`** é embarcada diretamente (sem starters Kogito Spring Boot 3.x), preservando Java 25 LTS, Spring Boot 4.2.0 e Jackson 3 (`tools.jackson.*`). O Jackson 2 (`com.fasterxml.jackson.*`) exigido internamente pelo FEEL coexiste em namespace separado sem conflito.

---

## 2. Fluxo Arquitetural

```mermaid
flowchart LR
    UI["Portal Angular — Área DMN<br/>(/kie-engines + Editor Visual iframe)"] -->|"REST + X-Tenant-Id"| CP["Control Plane<br/>(bounded context kiedmn)"]
    CP -->|"Anti-XXE · <= 512 KB<br/>DMNRuntimeBuilder"| KIE["org.kie:kie-dmn-core<br/>(10.2.0 Puro)"]
    CP -->|"kie_engines · kie_drafts ·<br/>kie_snapshots · kie_idempotency_keys"| DB[("MongoDB 8<br/>(plataforma_decisao_db)")]
    CP -->|"Embedded Outbox (lease 30s)<br/>DmnSnapshotChecksum"| K["Apache Kafka 4.2.2<br/>(kie.rules.published.v1)"]
    K -->|"Fan-out · pré-compila<br/>fora do caminho crítico (RN-015)"| KR["kie-engine-runtime<br/>(:8081+ / :8091..8093 · Zero MongoDB)"]
    KR -.->|"Heartbeat APACHE_KIE_DMN<br/>+ compilationTimeMs"| K
```

---

## 3. Detalhamento das Funcionalidades

### 3.1 Domínio Segregado e Cadastro de Motores DMN (`US-009`, `ADR-0003`, `RN-013`)

Mantém o ciclo de vida DMN completamente separado das tabelas nativas para evitar mistura operacional, colisão de chaves ou acoplamento de dependências.

- **Área exclusiva no Portal:** menu próprio **Motores DMN (KIE)** (`/kie-engines`), separado de `/engines`.
- **Chave composta e isolamento:** `engineKey` em `kebab-case` (`3..64` chars) identificado pela chave lógica `(tenantId, engineType = APACHE_KIE_DMN, engineKey)`, permitindo inclusive a mesma chave existir de forma independente em `NATIVE` e `APACHE_KIE_DMN` sem colisão na topologia (`RN-016`).
- **Metadados DMN específicos:** `modelNamespace` (URI `http`, `https` ou `urn`, até `255` caracteres) e `modelName` (`1..120` caracteres), além das mesmas políticas opcionais do Control Plane (`staticAnalysisPolicy`, `regressionGatePolicy`, `governancePolicy`, `auditPolicy`, `driftPolicy`).
- **Probe de saúde embarcado:** o endpoint `/actuator/health` do `control-plane` expõe o componente `kieDmn` (`UP`, `engineType: APACHE_KIE_DMN`, `kieVersion: 10.2.0`) via `KieDmnRuntimeProbeAdapter`.
- **Coleções MongoDB exclusivas:** `kie_engines`, `kie_drafts`, `kie_snapshots` e `kie_idempotency_keys` (sem misturar dados com `engines`, `rule_drafts` ou `rule_snapshots`).

### 3.2 Editor Visual DMN Sob Demanda e Hardening XML Anti-XXE (`US-010`, `RN-014`)

Permite modelar graficamente diagramas DMN completos no navegador sem onerar o bundle inicial do Portal e com defesa rigorosa contra payloads maliciosos.

- **Carregamento *lazy* isolado:** o pacote `@kie-tools/dmn-editor-standalone@10.2.0` é servido como asset estático sob demanda em `/assets/dmn-editor/index.js` e encapsulado em `iframe` isolado pelo componente `DmnVisualEditorHostComponent` (com ciclo de vida gerenciado via `DestroyRef` e suporte a `[readOnly]="true"` na inspeção de versões publicadas).
- **Fluxo de autoria em `/kie-engines/:engineKey/editor`:**
  - Alternância sincronizada entre **Editor Visual DMN** e **Código XML (.dmn)**.
  - Criação em 1 clique de um modelo DMN 1.5 válido inicial (com namespace padrão `https://www.omg.org/spec/DMN/20230324/MODEL/`).
  - Importação e exportação local de arquivos `.dmn`, com validação client-side e preservação do XML editado em caso de erro de validação do servidor.
- **Hardening obrigatório no backend (`KieDmnModelValidatorAdapter`):**
  - **Teto de tamanho:** rejeita payloads XML acima de **`524.288` bytes (`512 KB`)** em UTF-8 (`400 DMN_PAYLOAD_TOO_LARGE`), garantindo que eventos Kafka fiquem bem abaixo de `1 MB`.
  - **Defesa Anti-XXE:** bloqueia previamente declarações `<!DOCTYPE` e `<!ENTITY` e aplica parser JAXP endurecido (`400 DMN_SECURITY_VIOLATION`).
  - **Compilação real pré-salvamento:** compila o modelo via `DMNRuntimeBuilder` (`kie-dmn-core:10.2.0`) exigindo ao menos **`1` elemento `<decision>`** (`422 INVALID_DMN_MODEL`) e extrai automaticamente `modelSummary` (`modelNamespace`, `modelName`, `decisionNames`, `inputDataNames`).

### 3.3 DRDs Multi-Nó, Expressões FEEL, Scorecards e Ciclo Imutável (`US-011`..`US-015`, `US-018`, `RN-015`, `RN-016`, `RN-019`)

Suporta decisões compostas de negócio com execução de baixa latência no runtime dedicado e governança idêntica à trilha nativa.

- **DRD, FEEL e Scorecards:** avalia grafos de decisão encadeados, tabelas de decisão com *Hit Policies* DMN (ex.: `FIRST`, `UNIQUE`, `PRIORITY`, `COLLECT SUM`) e expressões FEEL tipadas. Suporta execução total (`evaluateAll`) ou seleção parcial via `decisionNames[]`.
- **Normalização segura para JSON/Jackson 3:** valores numéricos FEEL são normalizados recursivamente para `BigDecimal` e tipos temporais FEEL são convertidos para representação ISO serializável com segurança.
- **Publicação imutável e Embedded Outbox (`US-012`):**
  - Revalida anti-XXE, `512 KB` e compilação antes de publicar.
  - Gera SHA-256 canônico via `DmnSnapshotChecksum`, incrementa `publishedVersionSequence` (`$inc`/`$max`), registra idempotência (`kie_idempotency_keys` TTL `24h`) e grava em `kie_snapshots` com *Embedded Outbox* (`claim lease 30s`) publicando em `plataforma-decisao.kie.rules.published.v1`.
  - Mutações diretas em `/versions/{v}` retornam `405 Method Not Allowed` (`RN-006`).
- **Diff estrutural/XML e Rollback `vN+1` (`US-018`, `RN-019`):** `GET .../versions/diff` compara decisões, entradas e gera diff unificado XML; `POST .../versions/{v}/rollback` cria `vN+1` preservando o `checksumSha256` alvo e `rollbackOfVersion = vK`.
- **Pré-compilação no `kie-engine-runtime` (`US-013`, `RN-015`):** toda validação XML/XXE e compilação `DMNRuntime` ocorre **exclusivamente** no bootstrap HTTP ou no *hot-reload* Kafka (`compilationTimeMs` reportado em `/runtime/info` e no heartbeat). As requisições síncronas `POST /api/v1/evaluate` executam sobre o modelo pré-compilado em memória (`AtomicReference`), com **zero parsing XML** e **zero MongoDB**.
- **Topologia dedicada e exemplos (`US-014`, `US-015`):** visão dedicada em `/kie-engines/topology` e seção **Instâncias DMN em Execução** no detalhe do motor; exemplos prontos em [exemplos/](../../exemplos/README.md) (`credito-scorecard-dmn` com DRD de 3 decisões + `COLLECT SUM` e `elegibilidade-seguro-dmn` com DRD de 2 decisões + collection Insomnia v4).

---

## 4. Referência Técnica Consolidada

### 4.1 Rotas do Portal Angular (`:4200`)

| Rota | Finalidade |
| :--- | :--- |
| `/kie-engines` | Listagem paginada, busca e acesso à área exclusiva DMN (KIE) |
| `/kie-engines/topology` | Topologia dedicada filtrada para instâncias `APACHE_KIE_DMN` |
| `/kie-engines/new` · `/kie-engines/:engineKey/edit` | Cadastro/edição de metadados (`modelNamespace`, `modelName`) e políticas |
| `/kie-engines/:engineKey` | Detalhe do motor DMN, resumo do rascunho, instâncias ativas e atalhos |
| `/kie-engines/:engineKey/editor` | Editor visual `@kie-tools/dmn-editor-standalone` + aba XML `.dmn` |
| `/kie-engines/:engineKey/versions` | Publicação, histórico, gaveta *read-only* com diagrama DMN, diff e rollback |

### 4.2 Endpoints REST Principais (`control-plane :8080`)

| Método | Rota | Descrição |
| :--- | :--- | :--- |
| `POST` / `GET` | `/api/v1/kie-engines` | Cadastra ou lista motores `APACHE_KIE_DMN` |
| `GET` / `PUT` | `/api/v1/kie-engines/{engineKey}` | Consulta ou atualiza metadados/políticas DMN (`@Version`) |
| `GET` / `PUT` | `/api/v1/kie-engines/{engineKey}/draft` | Lê ou salva XML `.dmn` (anti-XXE, `<= 512 KB`, compilação real) |
| `POST` | `/api/v1/kie-engines/{engineKey}/simulate` | Sandbox DMN *read-only* (`DRAFT`/`PUBLISHED`, `decisionNames`) |
| `POST` | `/api/v1/kie-engines/{engineKey}/publish` | Publica snapshot DMN imutável (`Idempotency-Key`, Outbox Kafka) |
| `GET` | `/api/v1/kie-engines/{engineKey}/versions` · `/latest` · `/{v}` | Histórico paginado e snapshot completo *read-only* (`405` em escrita) |
| `GET` | `/api/v1/kie-engines/{engineKey}/versions/diff?from=&to=` | Diff estrutural (decisões/entradas) + diff unificado XML |
| `POST` | `/api/v1/kie-engines/{engineKey}/versions/{v}/rollback` | Rollback imutável criando `vN+1` |
| `GET` | `/api/v1/kie-engines/{engineKey}/instances` | Instâncias `APACHE_KIE_DMN` observadas via heartbeat |

### 4.3 Persistência MongoDB 8 e Mensageria Kafka

- **Coleções (`plataforma_decisao_db`):** `kie_engines`, `kie_drafts` (`@Version`), `kie_snapshots` (*append-only* + Outbox `claimUntil`/`claimOwner`) e `kie_idempotency_keys` (TTL `24h`).
- **Tópicos Kafka:**
  - `plataforma-decisao.kie.rules.published.v1` (partition key: `engineKey`, header `engineType=APACHE_KIE_DMN`).
  - `plataforma-decisao.kie.rules.published.v1-dlt` (envelopes malformados, SHA-256 divergente, XXE, `> 512 KB` ou FEEL inválido).
  - `plataforma-decisao.runtime.heartbeat.v1` (identificando `engineType=APACHE_KIE_DMN` e `compilationTimeMs`).
- **Execução local containerizada:** `docker compose -f Produtos/plataforma-decisao/infra/local/docker-compose.kie-runtimes.yml up -d --build` (`:8091`, `:8092` `credito-scorecard-dmn` e `:8093` `elegibilidade-seguro-dmn`).

### 4.4 Principais Erros (`ProblemDetail` — RFC 9457)

| Status | `code` | Gatilho |
| :--- | :--- | :--- |
| `400` | `INVALID_KIE_ENGINE_METADATA` / `DMN_PAYLOAD_TOO_LARGE` / `DMN_SECURITY_VIOLATION` | Metadados inválidos, XML `> 512 KB` ou tentativa XXE (`<!DOCTYPE`/`<!ENTITY`) |
| `404` | `KIE_ENGINE_NOT_FOUND` / `KIE_DRAFT_NOT_FOUND` / `KIE_SNAPSHOT_NOT_FOUND` | Motor, rascunho ou snapshot DMN inexistente |
| `405` | `METHOD_NOT_ALLOWED` | Tentativa de alterar versão DMN publicada (`RN-006`) |
| `409` | `KIE_ENGINE_ALREADY_EXISTS` / `KIE_ENGINE_CONCURRENCY_CONFLICT` / `KIE_DRAFT_CONCURRENCY_CONFLICT` / `IDEMPOTENCY_CONFLICT` | Chave duplicada, conflito otimista ou replay conflitante |
| `422` | `INVALID_DMN_MODEL` / `ROLLBACK_SAME_VERSION` | XML malformado, ausência de `<decision>`, erro de compilação DMN/FEEL ou rollback redundante |

---

## 5. Rastreabilidade e Navegação

- **Contratos completos:** [contratos-rest-control-plane.md](../contratos-rest-control-plane.md) e [contratos-rest-kie-engine-runtime.md](../contratos-rest-kie-engine-runtime.md)
- **ADR principal:** [ADR-0003](../../contexto/adrs/ADR-0003-motor-apache-kie-dmn.md)
- **Histórias:** [US-009](../../historias/concluidas/US-009-cadastro-motores-kie-dmn-area-portal.md), [US-010](../../historias/concluidas/US-010-editor-visual-dmn-rascunho-portal.md), [US-011](../../historias/concluidas/US-011-sandbox-dmn-simulacao-portal.md), [US-012](../../historias/concluidas/US-012-publicacao-imutavel-dmn-outbox-kafka.md), [US-013](../../historias/concluidas/US-013-executar-motor-isolado-apache-kie-runtime.md), [US-014](../../historias/concluidas/US-014-heartbeat-topologia-instancias-portal.md), [US-015](../../historias/concluidas/US-015-exemplos-dmn-benchmark-e2e-evidencias.md)
- **Regras:** [regras-negocio.md](../../contexto/regras-negocio.md) (`RN-013`..`RN-016`)
- **Navegação:** [← 1. Motores Nativos](./01-motores-nativos-tabelas-decisao.md) · [README principal](../../README.md) · [Próxima: 3. Simulação, Qualidade Preventiva & IA →](./03-simulacao-qualidade-preventiva-e-ia.md)
