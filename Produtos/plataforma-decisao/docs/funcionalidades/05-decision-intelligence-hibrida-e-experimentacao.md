---
tipo: documentacao-capacidade
camada: docs-produto
projeto: plataforma-decisao
status: ativo
atualizado_em: 2026-12-30
epicos: [EP-007, EP-008, EP-009]
historias: [US-022, US-027, US-028]
regras_negocio: [RN-003, RN-006, RN-007, RN-008, RN-013, RN-014, RN-015, RN-017, RN-022, RN-023, RN-028, RN-029]
adrs: [ADR-0006, ADR-0009, ADR-0010]
tags: [funcionalidades, conectores, ssrf, ml, pmml, onnx, gridfs, shadow-mode, champion-challenger]
---

# 5. Decision Intelligence Híbrida (Conectores, ML e Experimentação)

---

## 1. Visão Geral e Escopo da Capacidade

Evolui os motores determinísticos para um pipeline de **Decision Intelligence híbrida**, combinando **enriquecimento externo seguro**, **inferência de modelos preditivos ML (`PMML` e `ONNX`)** e **experimentação controlada em produção (`SHADOW` e `SPLIT` Champion/Challenger)** — tudo executado localmente nos runtimes isolados sem violar `RN-008`.

- **Personas atendidas:** Analista de Regras (`PER-01`), Engenheiro de Plataforma / SRE (`PER-02`) e Times de Risco / Data Science.
- **Módulos envolvidos:** `decision-core` (`enrichment`, `ml`, `experiment`), `control-plane` (`connector`, `mlregistry`, `experiment`), `engine-runtime`, `kie-engine-runtime` e Portal Angular (`/connectors`, `/ml-models`, aba de experimentos no motor).

---

## 2. Fluxo Arquitetural

```mermaid
flowchart LR
    Req["Requisição<br/>(REST / Gateway / Kafka)"] --> Enr["1. Conectores HTTP<br/>(Anti-SSRF pós-DNS · Cache · CB)"]
    Enr --> ML["2. Modelos ML em Memória<br/>(ONNX em Nativo/DMN · PMML em DMN)"]
    ML --> Exp["3. Slot Dual-Snapshot<br/>(Champion/Challenger SPLIT ou SHADOW)"]
    Exp --> Eval["4. Avaliação Regras / DMN<br/>(appliedModels[] + enrichmentWarnings[])"]
    Enr -.->|"HTTPS (Redirect.NEVER)"| Ext["APIs Externas"]
    Exp -.->|"Fila não-bloqueante (2048)"| Sh["Kafka: experiments.shadow.v1<br/>(shadow_comparisons TTL 30d)"]
    CP["Control Plane<br/>(GridFS <= 50 MB + Outbox)"] -->|"connectors.updated.v1 ·<br/>ml.models.published.v1 ·<br/>experiments.policy.v1"| Enr
```

---

## 3. Detalhamento das Funcionalidades

### 3.1 Ordem Determinística do Pipeline Híbrido

Em ambos os runtimes (`engine-runtime` e `kie-engine-runtime`), o fluxo executa exatamente na mesma sequência para garantir que modelos preditivos consumam dados enriquecidos e as regras determinísticas consumam ambos:

1. **Enriquecimento HTTP pré-avaliação (`US-027`)** — popula campos faltantes no payload de entrada.
2. **Inferência ML em memória (`US-028`)** — calcula scores preditos e os injeta no contexto de avaliação.
3. **Roteamento de Experimento (`US-022`)** — seleciona `CHAMPION` ou `CHALLENGER` (em `SPLIT`) ou agenda cópia assíncrona `SHADOW`.
4. **Avaliação determinística (`NATIVE` ou `APACHE_KIE_DMN`)** — produz a decisão final retornando `appliedModels[]`, `enrichmentWarnings[]` e `variant`.

### 3.2 Conectores Gerenciados de Enriquecimento (`US-027`, `ADR-0009`, `RN-028`)

Elimina lógica duplicada de integração HTTP nos sistemas consumidores com defesa rigorosa contra SSRF, vazamento de credenciais e falhas em cascata.

- **Gestão centralizada (`/connectors`):** CRUD completo (`POST`/`GET`/`PUT`/`DELETE /api/v1/connectors`), sonda controlada de conectividade (`/test`) e vínculos por motor (`GET`/`PUT /api/v1/{base}/{engineKey}/connectors`). Remover conector vinculado é bloqueado com **`409 CONNECTOR_IN_USE`**.
- **Validação Anti-SSRF em três camadas (`SsrfUrlValidator`):** executada no cadastro, no `/test` e **pós-resolução DNS** em runtime (contra *DNS rebinding*):
  - Bloqueia esquemas não-HTTPS (exceto loopback quando `APP_CONNECTORS_ALLOW_HTTP_LOCAL=true`).
  - Bloqueia *userinfo* embutido, fragmentos, `..`/`\\`/`//` no path, hosts fora de `APP_CONNECTORS_ALLOWED_HOSTS`, loopback, *link-local*/metadata (`169.254.169.254`), CGNAT, multicast e redes privadas IPv4/IPv6.
  - Clientes HTTP usam **`Redirect.NEVER`** para impedir bypass via `3xx`.
- **Segredos exclusivamente por referência:** MongoDB e Kafka armazenam apenas **`secretEnvVarName`** (`^[A-Z][A-Z0-9_]{1,63}$`). O token real é lido em runtime via `System.getenv(...)`.
- **Resiliência e performance no runtime (`EnrichmentService` / `KieEnrichmentService`):**
  - Sincronização via `plataforma-decisao.connectors.updated.v1` (invalida cache quando `configVersion` muda).
  - ***Skip-if-present*:** ignora a chamada externa quando todos os campos-alvo já vierem preenchidos na entrada.
  - Cache **LRU TTL bounded** (`10.000` entradas) e `SimpleCircuitBreaker` isolado por conector.
  - Políticas explícitas de falha: **`FAIL_OPEN_DEFAULT`** (aplica `defaultValues` e inclui entrada em `enrichmentWarnings[]`) ou **`FAIL_CLOSED`** (retorna **`503 ENRICHMENT_UNAVAILABLE`**).
- **Segurança contratual:** vínculos em motores nativos validam que os campos de destino pertencem ao contrato (`RN-003`).

### 3.3 Model Registry e Inferência ML Pure-Java (`PMML` e `ONNX`) (`US-028`, `ADR-0010`, `RN-029`)

Permite combinar scores de Machine Learning (regressões, scorecards e modelos tabulares lineares/logísticos) com regras de negócio sem depender de microsserviços Python externos nem bibliotecas nativas JNI frágeis.

- **Avaliadores *pure-Java* no `decision-core` (`com.plataformadecisao.core.ml`):**
  - **PMML 4.x (`PmmlModelValidator` + `PmmlModelEvaluator`):** parser DOM/JAXP com proteção estrita anti-XXE (bloqueia `<!DOCTYPE>` e entidades externas), suportando `Scorecard` e `RegressionModel`.
  - **ONNX (`OnnxModelValidator` + `OnnxModelEvaluator`):** parser *pure-Java* de Protobuf (`ModelProto`) sem JNI, garantindo portabilidade imediata em Java 25 LTS e containers Linux minimalistas.
- **Restrição por tipo de motor (`MlBindingValidator`):**
  - **`ONNX`:** suportado em `NATIVE` e `APACHE_KIE_DMN`.
  - **`PMML`:** restrito a `APACHE_KIE_DMN` (`422 INVALID_ML_BINDING` se vinculado a motor `NATIVE`).
- **Armazenamento de binários até `50 MB` (GridFS):** metadados ficam em `ml_models` e `ml_model_versions` (com `checksumSha256` e `tenantId`), enquanto os artefatos binários são gravados em streaming no **MongoDB GridFS** (`ml_artifacts.{files,chunks}`). O tópico Kafka `plataforma-decisao.ml.models.published.v1` trafega **apenas metadados leves** (nunca o binário).
- **Carga fora do caminho crítico e rastreabilidade:** os runtimes baixam o artefato via `GET /api/v1/ml-models/{modelKey}/versions/{version}/artifact`, validam `checksumSha256` e pré-carregam em memória antes da avaliação. Cada resposta expõe `appliedModels[]` (`modelKey`, `modelVersion`, `format`, `latencyMs`, `fallbackUsed`).
- **Política de falha e proteção:** vínculo `failClosed=true` responde `503 ML_MODEL_NOT_READY` se o modelo não estiver carregado; `failClosed=false` aplica fallback seguro (`fallbackUsed=true`). Depreciar modelo com vínculo ativo retorna `409 ML_MODEL_IN_USE`.

### 3.4 Experimentação em Produção: Shadow Mode e Champion/Challenger (`US-022`, `ADR-0006`, `RN-023`)

Valida versões candidatas contra tráfego produtivo real sem expor decisões críticas a risco abrupto e sem duplicar deployments Kubernetes.

- **Slot dual-version em memória (`ActiveExperimentSlot` / `ActiveKieExperimentSlot`):**
  - Cada motor aceita **no máximo `1` experimento `ACTIVE`** (garantido por índice parcial único em `experiment_policies`).
  - Publicação e rollback diretos ficam bloqueados (`409 ACTIVE_EXPERIMENT_CONFLICT`) enquanto houver experimento ativo.
  - Política distribuída via `plataforma-decisao.experiments.policy.v1` (*claim lease* `30s`). O runtime busca versões faltantes em `/versions/{v}` e pré-compila antes de ativar o slot atomicamente.
- **Modo `SHADOW` (Risco Zero):**
  - Retorna sempre o resultado da versão **`CHAMPION`**.
  - Dispara a avaliação `CHALLENGER` em pool limitado e não-bloqueante (`APP_EXPERIMENT_SHADOW_QUEUE_CAPACITY=2048`, `DiscardPolicy` se saturar).
  - Publica divergências em `plataforma-decisao.experiments.shadow.v1`, persistidas em `shadow_comparisons` (TTL `30` dias).
  - Execuções `SHADOW` **não** incrementam `executionsLastMinute` (`RN-017`).
- **Modo `SPLIT` (Champion/Challenger Determinístico):**
  - Divide tráfego entre `1%` e `99%` para `CHALLENGER` usando `DeterministicTrafficSplitter` (hash SHA-256 sem sinal `% 100` sobre `routingKey`), garantindo consistência para o mesmo cliente.
  - Permite ajustar percentual a quente (`PATCH`) com controle otimista (`@Version`).
- **Promoção e 4-olhos:** promover a `CHALLENGER` cria novo snapshot imutável **`vN+1`** (mesmo `checksumSha256`, `promotedFromExperimentId`) e publica política `STOPPED`. Motores com `fourEyesRequired=true` exigem aprovação 4-olhos (`202 Accepted`) na ativação e na promoção (`RN-022`).

---

## 4. Referência Técnica Consolidada

### 4.1 Endpoints REST (`control-plane :8080`)

| Método | Rota | Descrição |
| :--- | :--- | :--- |
| `POST/GET/PUT/DELETE` | `/api/v1/connectors[/{connectorKey}]` | CRUD de conectores HTTP (anti-SSRF + `secretEnvVarName`) |
| `POST` | `/api/v1/connectors/{connectorKey}/test` | Sonda controlada de conectividade (`Redirect.NEVER`) |
| `GET` / `PUT` | `/api/v1/{engines\|kie-engines}/{engineKey}/connectors` | Vínculos de conectores do motor |
| `POST/GET/DELETE` | `/api/v1/ml-models[/{modelKey}]` | Cadastro, listagem e depreciação (`409 ML_MODEL_IN_USE`) |
| `POST` / `GET` | `/api/v1/ml-models/{modelKey}/versions` | Upload multipart (`<= 50 MB`) para GridFS e histórico |
| `GET` | `/api/v1/ml-models/{modelKey}/versions/{v}/artifact` | Download binário com `X-Checksum-Sha256` |
| `GET` / `PUT` | `/api/v1/{engines\|kie-engines}/{engineKey}/ml-bindings` | Vínculos ML (`PMML` restrito a `APACHE_KIE_DMN`) |
| `GET` / `POST` / `PATCH` | `/api/v1/{engines\|kie-engines}/{engineKey}/experiments[/{id}\|/active]` | Criação (`SHADOW`/`SPLIT`), consulta e ajuste de `%` |
| `POST` / `GET` | `/api/v1/{engines\|kie-engines}/{engineKey}/experiments/{id}/{promote\|stop\|divergences}` | Promoção `vN+1`, parada e inspeção de divergências |

### 4.2 Persistência MongoDB 8, GridFS e Tópicos Kafka

- **Coleções:** `data_connectors`, `ml_models`, `ml_model_versions`, `ml_model_outbox`, `engine_ml_bindings`, `experiment_policies` (índice parcial único `status=ACTIVE`), `shadow_comparisons` (TTL `30d`).
- **GridFS:** `ml_artifacts.files` e `ml_artifacts.chunks` (`APP_ML_MAX_ARTIFACT_BYTES=52428800`).
- **Tópicos Kafka:** `connectors.updated.v1`, `ml.models.published.v1`, `experiments.policy.v1` (+ `-dlt`), `experiments.shadow.v1`.
- **Variáveis-chave:** `APP_CONNECTORS_ALLOWED_HOSTS`, `APP_CONNECTORS_ALLOW_HTTP_LOCAL`, `APP_ENRICHMENT_CONSUMER_AUTO_STARTUP`, `APP_EXPERIMENT_SHADOW_QUEUE_CAPACITY` (`2048`), `APP_EXPERIMENT_SHADOW_SAMPLE_RATE` (`0.1`), `APP_EXPERIMENT_SHADOW_TTL_SECONDS` (`2592000`).

### 4.3 Principais Erros (`ProblemDetail` — RFC 9457)

| Status | `code` | Gatilho |
| :--- | :--- | :--- |
| `409` | `CONNECTOR_IN_USE` / `ML_MODEL_IN_USE` / `EXPERIMENT_ALREADY_ACTIVE` / `ACTIVE_EXPERIMENT_CONFLICT` | Dependência ativa impedindo remoção, segundo experimento ou publish direto |
| `413` | `MODEL_ARTIFACT_TOO_LARGE` | Upload ML superior a `50 MB` |
| `422` | `SSRF_POLICY_VIOLATION` / `INVALID_ML_ARTIFACT` / `INVALID_ML_BINDING` / `INVALID_EXPERIMENT_CONFIG` | URL proibida, artefato XXE/corrompido, `PMML` em `NATIVE` ou `%` fora de `1..99` |
| `503` | `ENRICHMENT_UNAVAILABLE` / `ML_MODEL_NOT_READY` | Falha em conector `FAIL_CLOSED` ou modelo ML `failClosed` ausente no runtime |

---

## 5. Rastreabilidade e Navegação

- **ADRs:** [ADR-0006](../../contexto/adrs/ADR-0006-experimentos-shadow-champion-challenger.md), [ADR-0009](../../contexto/adrs/ADR-0009-conectores-enriquecimento-ssrf-resiliencia.md), [ADR-0010](../../contexto/adrs/ADR-0010-modelos-preditivos-ml-pmml-onnx-gridfs.md)
- **Histórias:** [US-022](../../historias/concluidas/US-022-shadow-mode-e-champion-challenger-split-trafego.md), [US-027](../../historias/concluidas/US-027-enriquecimento-dados-conectores-cache-fallback.md), [US-028](../../historias/concluidas/US-028-modelos-preditivos-ml-integrados-pmml-onnx.md)
- **Contratos:** [contratos-rest-control-plane.md](../contratos-rest-control-plane.md), [contratos-rest-engine-runtime.md](../contratos-rest-engine-runtime.md), [contratos-rest-kie-engine-runtime.md](../contratos-rest-kie-engine-runtime.md)
- **Navegação:** [← 4. Execução Distribuída, Gateway & Streaming](./04-execucao-distribuida-gateway-e-streaming.md) · [README principal](../../README.md) · [Próxima: 6. Auditoria LGPD, Trace & Decision Analytics →](./06-auditoria-lgpd-trace-e-decision-analytics.md)
