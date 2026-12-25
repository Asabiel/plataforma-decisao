---
id: ADR-0010
titulo: "Modelos Preditivos ML (PMML e ONNX) Versionados com GridFS e Avaliadores Pure-Java"
status: aceita
data: 2026-12-25
epico: EP-009
historias: [US-028]
regras_negocio: [RN-006, RN-007, RN-008, RN-013, RN-014, RN-015, RN-029]
---

# ADR-0010 — Modelos Preditivos ML (PMML e ONNX) Versionados com GridFS e Avaliadores Pure-Java

## Contexto
Decisões corporativas combinam modelos preditivos (scorecards, regressões e modelos lineares/logísticos) com políticas de negócio determinísticas. Embutir artefatos de até `50 MB` em documentos MongoDB ou mensagens Kafka viola limites de BSON (`16 MB`) e degrada o broker; além disso, bibliotecas nativas JNI (`onnxruntime`) introduzem fragilidade operacional entre Windows/JDK 25 e containers Linux minimalistas.

## Decisão
1. **Validadores e avaliadores *pure-Java* no `decision-core` (`com.plataformadecisao.core.ml`):**
   - **PMML 4.x (`PmmlModelValidator` + `PmmlModelEvaluator`):** parser DOM/JAXP com hardening estrito anti-XXE (`<!DOCTYPE>` e entidades externas bloqueados), suportando `Scorecard` e `RegressionModel`.
   - **ONNX (`OnnxModelValidator` + `OnnxModelEvaluator`):** parser *pure-Java* de Protobuf (`ModelProto`) sem dependências nativas JNI, garantindo portabilidade imediata em JDK 25 e imagens container mínimas.
   - **Restrição por tipo de motor (`MlBindingValidator`):** `ONNX` é suportado em `NATIVE` e `APACHE_KIE_DMN`; `PMML` é restrito a `APACHE_KIE_DMN` (`422 INVALID_ML_BINDING`).
2. **Armazenamento de binários em MongoDB GridFS (`<= 50 MB`):**
   - `control-plane` (`mlregistry/`) persiste metadados em `ml_models` e `ml_model_versions` (com `checksumSha256` e `tenantId`) e armazena os artefatos binários em GridFS (`ModelArtifactStoragePort`).
   - O evento Kafka `plataforma-decisao.ml.models.published.v1` (via outbox `MlModelOutboxRelayService`) trafega apenas metadados leves e checksum — **nunca** o binário.
3. **Execução híbrida nos runtimes (`Enrichment -> ML -> Rules/DMN`):**
   - `engine-runtime` e `kie-engine-runtime` fazem pré-carregamento em memória fora do caminho síncrono com validação obrigatória de `checksumSha256`.
   - `POST /api/v1/evaluate` expõe o campo aditivo `appliedModels[]` (`modelKey`, `modelVersion`, `format`, `latencyMs`, `fallbackUsed`).
   - Política explícita por vínculo: `failClosed=true` retorna `503 ML_MODEL_NOT_READY` quando o modelo não está carregado; `failClosed=false` aplica fallback seguro sem derrubar o runtime (`RN-008`).

## Consequências
- **Positivas:** zero dependências JNI frágeis; portabilidade total JDK 25; reprodutibilidade forte via `versionNumber` + `checksumSha256`; isolamento preservado (`RN-007`).
- **Trade-offs:** o escopo inicial de inferência ONNX/PMML pure-Java cobre modelos tabulares padronizados (`Scorecard`, `RegressionModel` e grafos lineares/sigmoid), podendo evoluir via nova implementação de `MlInferenceEngine` sem quebrar contratos de domínio.
