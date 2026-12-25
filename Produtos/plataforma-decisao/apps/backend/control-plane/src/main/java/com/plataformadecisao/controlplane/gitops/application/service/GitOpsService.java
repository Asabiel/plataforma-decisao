package com.plataformadecisao.controlplane.gitops.application.service;

import com.plataformadecisao.controlplane.gitops.domain.exception.GitOpsExceptions.GitOpsConfigNotFoundException;
import com.plataformadecisao.controlplane.gitops.domain.exception.GitOpsExceptions.InvalidGitOpsConfigException;
import com.plataformadecisao.controlplane.gitops.domain.exception.GitOpsExceptions.InvalidWebhookSignatureException;
import com.plataformadecisao.controlplane.gitops.domain.model.GitOpsModels.GitOpsConfig;
import com.plataformadecisao.controlplane.gitops.domain.model.GitOpsModels.GitOpsFileChange;
import com.plataformadecisao.controlplane.gitops.domain.model.GitOpsModels.GitOpsSyncRun;
import com.plataformadecisao.controlplane.gitops.domain.model.GitOpsModels.GitOpsWebhookPayload;
import com.plataformadecisao.controlplane.gitops.domain.port.out.GitOpsPorts.ApplyResult;
import com.plataformadecisao.controlplane.gitops.domain.port.out.GitOpsPorts.GitOpsArtifactApplierPort;
import com.plataformadecisao.controlplane.gitops.domain.port.out.GitOpsPorts.GitOpsConfigRepositoryPort;
import com.plataformadecisao.controlplane.gitops.domain.port.out.GitOpsPorts.GitOpsSecretResolverPort;
import com.plataformadecisao.controlplane.gitops.domain.port.out.GitOpsPorts.GitOpsSyncRunRepositoryPort;
import com.plataformadecisao.core.enrichment.SsrfUrlValidator;
import com.plataformadecisao.core.tenant.PromotionBundleCrypto;
import com.plataformadecisao.core.tenant.TenantId;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Sincronização declarativa GitOps por tenant: nunca armazena segredos literais, valida HMAC constant-time,
 * garante idempotência por {@code commitSha} e aplica exclusivamente como {@code DRAFT} ou {@code ChangeRequest} (US-030, RN-031).
 */
public class GitOpsService {

    private static final Pattern ENV_VAR_PATTERN = Pattern.compile("^[A-Z][A-Z0-9_]{2,63}$");

    private final GitOpsConfigRepositoryPort configRepo;
    private final GitOpsSyncRunRepositoryPort syncRunRepo;
    private final GitOpsSecretResolverPort secretResolver;
    private final GitOpsArtifactApplierPort artifactApplier;
    private final boolean allowHttpLocal;
    private final Clock clock;

    public GitOpsService(
        GitOpsConfigRepositoryPort configRepo,
        GitOpsSyncRunRepositoryPort syncRunRepo,
        GitOpsSecretResolverPort secretResolver,
        GitOpsArtifactApplierPort artifactApplier,
        boolean allowHttpLocal,
        Clock clock
    ) {
        this.configRepo = configRepo;
        this.syncRunRepo = syncRunRepo;
        this.secretResolver = secretResolver;
        this.artifactApplier = artifactApplier;
        this.allowHttpLocal = allowHttpLocal;
        this.clock = clock;
    }

    public record UpsertGitOpsConfigCommand(
        String repositoryUrl,
        String branch,
        String pathPrefix,
        String webhookSecretEnvVarName,
        boolean autoCreateChangeRequest,
        boolean enabled
    ) {
    }

    public GitOpsConfig upsertConfig(String rawTenantId, UpsertGitOpsConfigCommand cmd, String actorId) {
        TenantId tenantId = new TenantId(rawTenantId);
        if (cmd == null || cmd.repositoryUrl() == null || cmd.repositoryUrl().isBlank()) {
            throw new InvalidGitOpsConfigException("repositoryUrl é obrigatório.");
        }
        try {
            SsrfUrlValidator.validateUrl(cmd.repositoryUrl().trim(), "/", Set.of(), allowHttpLocal);
        } catch (IllegalArgumentException ex) {
            throw new InvalidGitOpsConfigException("repositoryUrl inválida ou bloqueada por anti-SSRF: " + ex.getMessage());
        }
        if (cmd.branch() == null || cmd.branch().isBlank()) {
            throw new InvalidGitOpsConfigException("branch é obrigatório.");
        }
        if (cmd.webhookSecretEnvVarName() == null || !ENV_VAR_PATTERN.matcher(cmd.webhookSecretEnvVarName().trim()).matches()) {
            throw new InvalidGitOpsConfigException("webhookSecretEnvVarName inválido: use apenas nome de variável de ambiente [A-Z0-9_].");
        }

        Optional<GitOpsConfig> existing = configRepo.findByTenantId(tenantId.value());
        GitOpsConfig updated = new GitOpsConfig(
            existing.map(GitOpsConfig::id).orElse(null),
            tenantId.value(),
            cmd.repositoryUrl().trim(),
            cmd.branch().trim(),
            cmd.pathPrefix() == null ? "" : cmd.pathPrefix().trim(),
            cmd.webhookSecretEnvVarName().trim(),
            cmd.autoCreateChangeRequest(),
            cmd.enabled(),
            actorId,
            existing.map(GitOpsConfig::version).orElse(null),
            clock.instant()
        );
        return configRepo.save(updated);
    }

    public GitOpsConfig getConfig(String tenantId) {
        return configRepo.findByTenantId(tenantId)
            .orElseThrow(() -> new GitOpsConfigNotFoundException("Configuração GitOps não encontrada para tenant: " + tenantId));
    }

    public List<GitOpsSyncRun> listSyncRuns(String tenantId, int limit) {
        return syncRunRepo.findByTenant(tenantId, Math.max(1, Math.min(limit, 100)));
    }

    public GitOpsSyncRun handleWebhook(String configId, byte[] rawBody, String signatureHeader, GitOpsWebhookPayload payload) {
        GitOpsConfig config = configRepo.findById(configId)
            .orElseThrow(() -> new GitOpsConfigNotFoundException("Configuração GitOps não encontrada: " + configId));

        String secret = secretResolver.resolveEnvVar(config.webhookSecretEnvVarName())
            .filter(s -> !s.isBlank())
            .orElseThrow(() -> new InvalidWebhookSignatureException("Variável de segredo do webhook não configurada."));

        if (!PromotionBundleCrypto.verifyWebhookHmacSha256Hex(rawBody, signatureHeader, secret)) {
            throw new InvalidWebhookSignatureException("Assinatura HMAC-SHA256 do webhook GitOps inválida.");
        }

        if (payload == null || payload.commitSha() == null || payload.commitSha().isBlank()) {
            throw new InvalidGitOpsConfigException("Payload do webhook deve informar commitSha.");
        }

        Optional<GitOpsSyncRun> previous = syncRunRepo.findByConfigAndCommitSha(configId, payload.commitSha().trim());
        if (previous.isPresent()) {
            GitOpsSyncRun existing = previous.get();
            return new GitOpsSyncRun(
                existing.id(), existing.configId(), existing.tenantId(), existing.commitSha(),
                existing.branch(), "DUPLICATE_IGNORED", existing.appliedFiles(),
                existing.createdChangeRequestIds(), null, clock.instant()
            );
        }

        if (!config.enabled()) {
            return syncRunRepo.save(new GitOpsSyncRun(
                null, config.id(), config.tenantId(), payload.commitSha().trim(),
                payload.branch(), "SKIPPED_DISABLED", List.of(), List.of(), null, clock.instant()
            ));
        }

        List<String> applied = new ArrayList<>();
        List<String> createdCrs = new ArrayList<>();
        String error = null;
        String status = "APPLIED";
        String actor = (payload.actor() == null || payload.actor().isBlank()) ? "gitops-webhook" : payload.actor();

        try {
            List<GitOpsFileChange> files = payload.files() == null ? List.of() : payload.files();
            for (GitOpsFileChange file : files) {
                if (file == null || file.path() == null) {
                    continue;
                }
                if (!config.pathPrefix().isBlank() && !file.path().startsWith(config.pathPrefix())) {
                    continue;
                }
                ApplyResult res = artifactApplier.applyAsDraft(
                    config.tenantId(), file, config.autoCreateChangeRequest(), actor, payload.commitSha().trim()
                );
                if (res.applied()) {
                    applied.add(file.path());
                }
                if (res.changeRequestId() != null) {
                    createdCrs.add(res.changeRequestId());
                }
            }
        } catch (Exception ex) {
            status = "FAILED";
            error = ex.getMessage();
        }

        return syncRunRepo.save(new GitOpsSyncRun(
            null, config.id(), config.tenantId(), payload.commitSha().trim(),
            payload.branch() == null ? config.branch() : payload.branch(),
            status, applied, createdCrs, error, clock.instant()
        ));
    }
}
