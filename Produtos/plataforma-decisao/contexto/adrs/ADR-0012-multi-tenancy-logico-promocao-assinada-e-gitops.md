---
id: ADR-0012
titulo: "Multi-Tenancy Lógico Retrocompatível, Promoção Assinada e Sincronização GitOps"
status: aceita
data: 2026-12-25
epico: EP-009
historias: [US-030]
regras_negocio: [RN-001, RN-006, RN-007, RN-013, RN-014, RN-021, RN-022, RN-031]
---

# ADR-0012 — Multi-Tenancy Lógico Retrocompatível, Promoção Assinada e Sincronização GitOps

## Contexto
A adoção corporativa exige segregação lógica por squad/domínio (`tenantId`), promoção segura entre ambientes (`DEV -> HML -> PRD`) sem edição manual e integração declarativa com repositórios Git, mantendo 100% de retrocompatibilidade com dados e contratos legados.

## Decisão
1. **Multi-tenancy lógico discriminado por `tenantId` (default `"default"`):**
   - `TenantId` (`decision-core`) valida identificadores em `kebab-case`, com constante `DEFAULT = "default"`.
   - `DefaultTenantMigrationRunner` executa no startup de forma idempotente: garante o tenant `"default"`, preenche `tenantId = "default"` em documentos legados e substitui índices únicos antigos por índices compostos iniciando em `tenantId` nas coleções operacionais (`engines`, `rule_drafts`, `rule_snapshots`, `kie_engines`, `kie_drafts`, `kie_snapshots`, `data_connectors`).
   - `TenantContextFilter` lê `X-Tenant-Id` e valida contra as claims JWT quando `app.security.enabled=true` com comportamento *fail-closed* (`403 TENANT_ACCESS_DENIED`, nunca caindo silenciosamente em `"default"`).
   - Os runtimes (`engine-runtime` e `kie-engine-runtime`) incluem `tenantId` no heartbeat e filtram mensagens Kafka por `(tenantId, engineKey)` com fallback retrocompatível para `"default"`.
2. **Pacotes de Promoção Assinados (`promotion/` + `PromotionBundleCrypto`):**
   - Exporta snapshots publicados em manifesto canônico JSON assinado via `Ed25519` (preferencial) ou `HMAC-SHA256`, acompanhado de `checksumSha256` e lista de dependências (`requiredConnectorKeys`, `requiredMlModelRefs`).
   - Importação verifica checksum, assinatura e existência de dependências no tenant destino (`422 CHECKSUM_MISMATCH`, `422 SIGNATURE_INVALID`, `422 MISSING_BUNDLE_DEPENDENCY`), suporta idempotência via `Idempotency-Key`, modo `AS_DRAFT` ou `PROMOTE`, e abre `ChangeRequest` (`PROMOTE_BUNDLE`) quando `fourEyesRequired=true` (`RN-022`).
3. **GitOps Declarativo Seguro (`gitops/`):**
   - Configurações armazenam apenas o **nome da variável de ambiente** do segredo (`webhookSecretEnvVarName`) — nunca segredos literais — e validam `repositoryUrl` via `SsrfUrlValidator`.
   - Webhooks `POST /api/v1/gitops/webhooks/{configId}` validam assinatura HMAC-SHA256 em tempo constante (`401 INVALID_WEBHOOK_SIGNATURE`), garantem idempotência por `commitSha` (`DUPLICATE_IGNORED`) e aplicam artefatos exclusivamente como `DRAFT` ou `ChangeRequest` (`RN-006`).

## Consequências
- **Positivas:** zero downtime e retrocompatibilidade total na migração; promoção verificável criptograficamente entre ambientes; aderência estrita a 4-olhos e proteção contra webhooks forjados.
- **Trade-offs:** compartilhamento do banco MongoDB lógico requer disciplina contínua de incluir `tenantId` em novos índices e consultas.
