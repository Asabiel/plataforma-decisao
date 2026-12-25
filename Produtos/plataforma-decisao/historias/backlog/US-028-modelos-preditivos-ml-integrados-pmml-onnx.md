---
id: US-028
epico: EP-009
titulo: "Integrar modelos preditivos ML (PMML e ONNX) versionados às decisões"
status: backlog
prioridade: media
regras_negocio: [RN-006, RN-007, RN-008, RN-013, RN-014, RN-015, RN-029]
adrs: [ADR-0001, ADR-0002, ADR-0003, ADR-0010]
atualizado_em: 2026-12-24
tags: [historia, ml, pmml, onnx, decision-intelligence, score, ep-009]
---

# US-028 — Integrar modelos preditivos ML (PMML e ONNX) versionados às decisões

> **História Evolutiva em 4 Camadas:** história em `backlog/` com Camadas 1 e 2 refinadas; aguardando Camada 3 (BDD via `garantir-qualidade`) para cumprir o DoR. Consulte [quality-gates.md](../../../../vault/04-qualidade/quality-gates.md).

---

## Camada 1 — Visão de Negócio (`criar-historia-negocio`)

### 1.1 Contexto e Valor de Negócio
Decisões maduras de crédito, fraude e precificação raramente são apenas `if/else`: elas combinam **modelos preditivos** (ex.: score de inadimplência XGBoost/LightGBM, regressão logística, scorecard) com **políticas de negócio determinísticas** (ex.: *"se score >= 0.72 e cliente sem bloqueio regulatório, aprovar limite X"*).

O ecossistema **Apache KIE 10.2.0** já suporta nativamente **PMML** invocável dentro de modelos DMN, e o padrão aberto **ONNX** permite executar modelos treinados em Python/PyTorch/scikit-learn diretamente na JVM via ONNX Runtime. Esta história cria o **Model Registry leve** e a execução híbrida **Rules + ML** com o mesmo isolamento, imutabilidade e baixa latência da plataforma.

### 1.2 Narrativa da História
- **Como** Analista de Regras de Negócio (`PER-01`) e Engenheiro de Plataforma / SRE (`PER-02`)
- **Quero** registrar modelos preditivos versionados nos formatos `PMML` e `ONNX` (com assinatura SHA-256 e esquema de entrada/saída) e vinculá-los a motores `NATIVE` ou `APACHE_KIE_DMN`
- **Para que** as regras determinísticas consumam scores de ML em tempo real sem depender de microsserviços Python separados nem quebrar a reprodutibilidade das versões publicadas.

### 1.3 Regras de Negócio Vinculadas
*(Registradas em [regras-negocio.md](../../contexto/regras-negocio.md))*
- `RN-006`, `RN-007`: Artefatos ML publicados são imutáveis e distribuídos exclusivamente para os motores vinculados.
- `RN-008`, `RN-015`: Pré-carregamento/compilação ocorre no bootstrap ou *hot-reload* — **nunca** durante a requisição síncrona.
- `RN-013`, `RN-014`: XML `.pmml` respeita hardening anti-XXE; ambos os tipos de motor suportam `ONNX`, e `APACHE_KIE_DMN` suporta adicionalmente `PMML` nativo (`kie-pmml`).
- `RN-029` *(proposta)*: Artefatos `PMML`/`ONNX` imutáveis (`modelKey`, `versionNumber`, `checksumSha256`), teto `50 MB`, rejeição de arquivo corrompido sem derrubar modelo ativo e retorno de `modelVersion` utilizada na avaliação.

### 1.4 Critérios de Aceite de Negócio
- `CA-01` **Registro e versionamento imutável de modelos ML:** Permite cadastrar `modelKey` (`kebab-case`) e enviar novas versões de artefatos `.pmml` ou `.onnx` (`<= 50 MB`), declarando esquema de entrada/saída esperado e gerando `versionNumber` sequencial e `checksumSha256`.
- `CA-02` **Validação rigorosa no upload:** Arquivos `.pmml` com XXE/DTD ou erro estrutural são rejeitados (`400`/`422`); arquivos `.onnx` inválidos ou incompatíveis com ONNX Runtime são rejeitados (`422 INVALID_ML_MODEL`); uploads acima de `50 MB` retornam `413`.
- `CA-03` **Pré-execução e vinculação ao motor:** Ao vincular um modelo ML (`modelKey`, `versionNumber` fixada!) a um motor:
  - Em `NATIVE`: o runtime executa o modelo `ONNX` (mapeando `input -> modelInputs -> targetInputField`) antes da tabela de decisão.
  - Em `APACHE_KIE_DMN`: suporta invocação de `PMML` nativo via `kie-pmml` (BKM/FEEL) **ou** pré-execução de `ONNX` injetando o score no contexto DMN.
- `CA-04` **Rastreabilidade e integridade:** A resposta `POST /api/v1/evaluate` (e o *Decision Trace* da `US-024`) expõem `appliedModels: [{ modelKey, versionNumber, format, inferenceTimeMs }]`. Divergência de `checksumSha256` no runtime rejeita o carregamento para DLT mantendo o modelo anterior ativo (`RN-008`).
- `CA-05` **Simulação no Sandbox:** O Sandbox do Portal (`US-003`/`US-011`) executa o modelo vinculado (ou versão informada) para validar ponta a ponta regras + score antes de publicar.

### 1.5 Escopo, Fora de Escopo e Dependências
- **Inclui:** Model Registry (`ml_models` + armazenamento de artefatos via `ModelArtifactStoragePort` com adaptador local/GridFS/S3-compatível), pré-carregamento `kie-pmml` e `onnxruntime`, distribuição via Kafka e vinculação nos motores.
- **Não inclui (fora de escopo desta fatia):** treinamento de modelos, *feature store* online, GPU inference ou monitoramento de acurácia com *ground truth* atrasado.
- **Dependências:** `US-005`, `US-013`, `US-017`, e integração opcional com `US-024` (registro de `appliedModels` no trace).

---

## Camada 2 — Refinamento Técnico / Engenharia de Software (`refinar-historia-tecnica`)

### 2.1 Análise de Impacto Arquitetural
- **Decisão Arquitetural / Nova ADR:** **criar `ADR-0010-modelos-ml-pmml-onnx-runtime.md`** documentando a escolha de `kie-pmml` (10.2.0) + `com.microsoft.onnxruntime:onnxruntime` (CPU), estratégia de armazenamento de binários fora do documento principal MongoDB (GridFS / Object Storage S3-compatível via `ModelArtifactStoragePort`) e download HTTP/streaming com SHA-256 nos runtimes (nunca embutindo binário de `50 MB` no evento Kafka!).
- **`decision-core` (`com.plataformadecisao.core.ml`):**
  - Value objects: `MlModelFormat` (`PMML`, `ONNX`), `MlModelBinding`, `AppliedModelInfo`, `MlModelMetadata`.
- **`control-plane` (novo pacote `com.plataformadecisao.controlplane.mlregistry`):**
  - Upload multipart em streaming para `ModelArtifactStoragePort` (adaptador padrão: **MongoDB GridFS** em `plataforma_decisao_db`, sem estourar o limite BSON de `16 MB`, com adaptador futuro S3/MinIO plugável).
  - Validação imediata via `PmmlModelValidatorAdapter` (anti-XXE + compilação `kie-pmml`) e `OnnxModelValidatorAdapter` (`OrtEnvironment.createSession` em validação).
  - Outbox Relay publicando metadados leves em `plataforma-decisao.ml.models.published.v1`.
- **`engine-runtime` & `kie-engine-runtime` (zero MongoDB):**
  - Novo adaptador `MlModelRunnerAdapter`: baixa o artefato via `GET /api/v1/ml-models/{modelKey}/versions/{version}/artifact` (com verificação de SHA-256 + cache em `/tmp/ml-models` — `emptyDir` já previsto na `US-017` com `readOnlyRootFilesystem: true`), instancia `OrtSession` / `PMMLRuntime` fora do caminho síncrono e troca atomicamente via `AtomicReference`.
  - **Ordem determinística de execução quando combinado com `US-027`:** **`1. Conectores de Enriquecimento (US-027) → 2. Modelos ML pré-executados (US-028) → 3. Avaliação das Regras/DMN`**, permitindo que modelos preditivos consumam dados enriquecidos e as regras consumam ambos.
  - **Impacto de imagem Docker:** `onnxruntime` requer `libstdc++`/`glibc` compatível na imagem base JRE 25 (não usar Alpine musl puro).
- **Frontend Angular (`apps/frontend/src/app/features/ml-models/`):** rota lazy `/ml-models` e seção de vínculo nos detalhes de motor.

### 2.2 Contratos REST (OpenAPI)

| Método e Rota | Request DTO / Query | Response (`2xx`) | Erros (`ProblemDetail`) | Idempotência |
| :--- | :--- | :--- | :--- | :--- |
| `POST /api/v1/ml-models` | `{ modelKey, name, description?, format: PMML\|ONNX }` | `201 Created` | `400`, `409 ML_MODEL_ALREADY_EXISTS`, `422` | Não |
| `GET /api/v1/ml-models` | Query: `page`, `size`, `format?`, `search?` | `200 OK` (`PagedResponse<MlModelSummary>`) | — | Sim (`GET`) |
| `POST /api/v1/ml-models/{modelKey}/versions` | Multipart: `file` (`<= 50 MB`) + `metadata` (`inputSchema`, `outputSchema`, `releaseNotes`) | `201 Created` (`MlModelVersionResponse` com `checksumSha256`) | `400 DMN_SECURITY_VIOLATION`, `404`, `413 ML_MODEL_TOO_LARGE`, `422 INVALID_ML_MODEL` | Sim (`Idempotency-Key`) |
| `GET /api/v1/ml-models/{modelKey}/versions/{version}/artifact` | — | `200 OK` (`application/octet-stream` + header `X-Checksum-Sha256`) | `404` | Sim (`GET`) |
| `PUT /api/v1/{base}/{engineKey}/ml-bindings` *(base: `engines` \| `kie-engines`)* | `{ bindings: [{ modelKey, versionNumber, inputMapping, outputMapping, enabled }] }` | `200 OK` | `404`, `422 INCOMPATIBLE_ML_FORMAT` (ex.: `PMML` em `NATIVE`) | Sim |
| `POST /api/v1/evaluate` *(runtimes)* | Inalterado | Campo aditivo opcional `appliedModels[]` | `503 ML_MODEL_NOT_READY` (se vínculo obrigatório sem carga) | — |

### 2.3 Mensageria Kafka (KRaft)
- **Novo tópico:** `plataforma-decisao.ml.models.published.v1` (DLT: `*-dlt`).
- **Partition Key:** `modelKey`.
- **Payload leve (sem binário!):** `{ modelKey, versionNumber, format, checksumSha256, sizeBytes, artifactPath, inputSchema, outputSchema, publishedAt }`.
- **Fan-out:** runtimes interessados baixam o artefato via HTTP com retry exponencial e validam SHA-256 antes de ativar (`RN-029`).

### 2.4 Modelagem MongoDB (`plataforma_decisao_db`)
- **Coleção `ml_models`:**
  - Campos: `_id`, `modelKey`, `name`, `description`, `format` (`PMML`|`ONNX`), `latestVersion`, `version` (`@Version`), `createdAt`, `updatedAt`.
  - Índices: `{ modelKey: 1 }` (`unique: true`).
- **Coleção `ml_model_versions`:**
  - Campos: `_id`, `modelKey`, `versionNumber`, `format`, `artifactId` (ref GridFS), `checksumSha256`, `sizeBytes`, `inputSchema`, `outputSchema`, `releaseNotes`, `dispatch` (`status`, `claimUntil`, `claimOwner`), `publishedBy`, `publishedAt`.
  - Índices: `{ modelKey: 1, versionNumber: 1 }` (`unique: true`), `{ "dispatch.status": 1, "dispatch.claimUntil": 1 }`.
- **GridFS buckets:** `ml_artifacts.files` e `ml_artifacts.chunks` (suporta arquivos até `50 MB` com streaming).

### 2.5 Impacto Frontend Angular 22+
- **Rotas lazy:** `/ml-models` (listagem, upload de nova versão com validação de extensão/tamanho e visualização de schema/checksum).
- **Detalhe de motor (nativo e DMN):** seção *"Modelos Preditivos Vinculados"* permitindo fixar versão imutável e mapear campos entrada/saída (`PMML` exibido apenas em `APACHE_KIE_DMN`).
- **Sandbox:** exibe scores calculados e `appliedModels[]` no painel de resultado.

### 2.6 Requisitos Não Funcionais (Segurança, Performance, Observabilidade)
- **Segurança:** proteção anti-XXE em `.pmml`, teto `50 MB` em streaming, validação SHA-256 obrigatória no download e execução ONNX com `IntraOpNumThreads` limitado ao cgroup do container.
- **Performance:** inferência CPU em memória (`< 5 ms` típico para modelos tabulares/GBDT em ONNX/PMML); fechamento correto (`close()`) de `OrtSession` substituída para evitar vazamento de memória nativa *off-heap*!
- **Observabilidade:** `plataforma_decisao_ml_inference_duration_seconds` (`modelKey`, `format`), `plataforma_decisao_ml_inference_total` e `plataforma_decisao_ml_model_load_failures_total`.

### 2.7 Decomposição em Tarefas Técnicas
- [ ] **Backend Core:** Criar value objects e validadores de binding (`PMML` restrito a `APACHE_KIE_DMN`, `ONNX` em ambos) em `decision-core`.
- [ ] **Backend Control Plane:** Criar pacote `mlregistry`, `ModelArtifactStoragePort` (GridFS), validadores `PMML` (`kie-pmml`) e `ONNX` (`onnxruntime`), Outbox `ml.models.published.v1` e rotas `/api/v1/ml-models*`.
- [ ] **Backend Runtimes:** Implementar download streaming + verificação SHA-256 + `MlModelRunnerAdapter` (com `close()` seguro em swap) e `appliedModels[]`.
- [ ] **Frontend Angular:** Criar feature `features/ml-models/`, vínculo em motores e exibição no Sandbox.
- [ ] **Testes Unitários / Mutação / Integração / E2E:** Testes com modelo `.pmml` e `.onnx` minúsculos reais de fixture, corrupção SHA-256 e liberação de memória; Testcontainers (`mongo:8` GridFS + `apache/kafka:4.2.2`); PITest `>= 80%`; Vitest/StrykerJS `>= 75%`; Playwright E2E.
- [ ] **Documentação / ADR / Sync:** Criar `ADR-0010`, atualizar `README.md`/Dockerfiles (`glibc` + `/tmp` size), contratos REST, promover `RN-029` e atualizar `CHANGELOG.md`.

---

## Camada 3 — Qualidade e Casos de Teste BDD (`garantir-qualidade`)

> *A ser preenchida pela habilidade `garantir-qualidade` (Modo 1: BDD) antes de mover a história para `refinadas/`.*

---

## Camada 4 — Registro de Entrega e Sincronização (`escrever-documentacao`)

> *A ser preenchida ao concluir implementação, testes e validação local.*
