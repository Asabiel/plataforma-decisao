package com.plataformadecisao.controlplane.tenant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.plataformadecisao.controlplane.governance.domain.model.ChangeRequest;
import com.plataformadecisao.controlplane.governance.domain.model.ChangeRequestStatus;
import com.plataformadecisao.controlplane.governance.domain.model.ChangeRequestType;

import com.plataformadecisao.controlplane.gitops.application.service.GitOpsService;
import com.plataformadecisao.controlplane.gitops.application.service.GitOpsService.UpsertGitOpsConfigCommand;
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
import com.plataformadecisao.controlplane.governance.domain.model.ActorPrincipal;
import com.plataformadecisao.controlplane.governance.domain.model.PlatformRole;
import com.plataformadecisao.controlplane.promotion.adapter.out.crypto.CryptoPromotionBundleSignerAdapter;
import com.plataformadecisao.controlplane.promotion.application.service.PromotionBundleService;
import com.plataformadecisao.controlplane.promotion.domain.exception.PromotionExceptions.BundleChecksumMismatchException;
import com.plataformadecisao.controlplane.promotion.domain.exception.PromotionExceptions.InvalidBundleSignatureException;
import com.plataformadecisao.controlplane.promotion.domain.exception.PromotionExceptions.MissingBundleDependencyException;
import com.plataformadecisao.controlplane.promotion.domain.exception.PromotionExceptions.PromotionBundleNotFoundException;
import com.plataformadecisao.controlplane.promotion.domain.model.PromotionModels.PromotionImportMode;
import com.plataformadecisao.controlplane.promotion.domain.model.PromotionModels.PromotionRecord;
import com.plataformadecisao.controlplane.promotion.domain.port.out.PromotionPorts.ExportableSnapshot;
import com.plataformadecisao.controlplane.promotion.domain.port.out.PromotionPorts.PromotionEngineGatewayPort;
import com.plataformadecisao.controlplane.promotion.domain.port.out.PromotionPorts.PromotionRecordRepositoryPort;
import com.plataformadecisao.controlplane.tenant.application.service.TenantContextHolder;
import com.plataformadecisao.controlplane.tenant.application.service.TenantManagementService;
import com.plataformadecisao.controlplane.tenant.application.service.TenantManagementService.CreateTenantCommand;
import com.plataformadecisao.controlplane.tenant.domain.exception.TenantExceptions.InvalidTenantException;
import com.plataformadecisao.controlplane.tenant.domain.exception.TenantExceptions.TenantAccessDeniedException;
import com.plataformadecisao.controlplane.tenant.domain.exception.TenantExceptions.TenantAlreadyExistsException;
import com.plataformadecisao.controlplane.tenant.domain.exception.TenantExceptions.TenantNotFoundException;
import com.plataformadecisao.controlplane.tenant.domain.model.Tenant;
import com.plataformadecisao.controlplane.tenant.domain.port.out.TenantRepositoryPort;
import com.plataformadecisao.core.tenant.PromotionBundleCrypto;
import com.plataformadecisao.core.tenant.PromotionBundleManifest;
import com.plataformadecisao.core.tenant.TenantId;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.EnumSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class TenantPromotionGitOpsServicesTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-25T12:00:00Z"), ZoneOffset.UTC);

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    @Test
    void shouldManageTenantsContextAndExceptions() {
        TenantRepositoryPort repo = mock(TenantRepositoryPort.class);
        when(repo.save(any())).thenAnswer(i -> i.getArgument(0));
        TenantManagementService service = new TenantManagementService(repo, CLOCK);

        Tenant created = service.create(new CreateTenantCommand("tenant-a", "Tenant A", "Squad A"));
        assertThat(created.tenantId().value()).isEqualTo("tenant-a");
        assertThat(created.active()).isTrue();

        when(repo.existsByTenantId("tenant-a")).thenReturn(true);
        assertThatThrownBy(() -> service.create(new CreateTenantCommand("tenant-a", "Dup", "")))
            .isInstanceOf(TenantAlreadyExistsException.class)
            .satisfies(e -> assertThat(((TenantAlreadyExistsException) e).getCode()).isEqualTo("TENANT_ALREADY_EXISTS"));

        assertThatThrownBy(() -> service.create(new CreateTenantCommand("BAD", "X", "")))
            .isInstanceOf(InvalidTenantException.class)
            .satisfies(e -> assertThat(((InvalidTenantException) e).getCode()).isEqualTo("INVALID_TENANT_ID"));

        assertThatThrownBy(() -> service.updateStatus("default", false))
            .isInstanceOf(InvalidTenantException.class);

        when(repo.findByTenantId("tenant-a")).thenReturn(Optional.of(created));
        assertThat(service.updateStatus("tenant-a", false).active()).isFalse();

        when(repo.findByTenantId("missing")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.get("missing"))
            .isInstanceOf(TenantNotFoundException.class)
            .satisfies(e -> assertThat(((TenantNotFoundException) e).getCode()).isEqualTo("TENANT_NOT_FOUND"));
        assertThat(service.get("tenant-a")).isEqualTo(created);
        when(repo.findAll()).thenReturn(List.of(created));
        assertThat(service.listAll()).containsExactly(created);
        assertThatThrownBy(() -> service.create(null)).isInstanceOf(InvalidTenantException.class);
        assertThatThrownBy(() -> service.get(null)).isInstanceOf(InvalidTenantException.class);
        assertThatThrownBy(() -> service.updateStatus("missing", false)).isInstanceOf(TenantNotFoundException.class);
        assertThatThrownBy(() -> new Tenant(null, null, "Name", "", true, null, CLOCK.instant(), CLOCK.instant()))
            .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new Tenant(null, new TenantId("tenant-b"), "   ", "", true, null, CLOCK.instant(), CLOCK.instant()))
            .isInstanceOf(IllegalArgumentException.class);

        assertThat(new TenantAccessDeniedException("no").getCode()).isEqualTo("TENANT_ACCESS_DENIED");
        TenantContextHolder.set(new TenantId("tenant-a"));
        assertThat(TenantContextHolder.currentId()).isEqualTo("tenant-a");
        assertThat(TenantContextHolder.isDefault()).isFalse();
        TenantContextHolder.set(null);
        assertThat(TenantContextHolder.isDefault()).isTrue();
        TenantContextHolder.set(new TenantId("tenant-a"));
        TenantContextHolder.clear();
        assertThat(TenantContextHolder.isDefault()).isTrue();
    }

    @Test
    void shouldExportVerifyRejectTamperedAndImportPromotionBundles() {
        PromotionRecordRepositoryPort recordRepo = mock(PromotionRecordRepositoryPort.class);
        PromotionEngineGatewayPort gateway = mock(PromotionEngineGatewayPort.class);
        KeyPair kp = PromotionBundleCrypto.generateEd25519KeyPair();
        CryptoPromotionBundleSignerAdapter signer = new CryptoPromotionBundleSignerAdapter(
            "ED25519",
            "key-1",
            "secret-hmac",
            Base64.getEncoder().encodeToString(kp.getPrivate().getEncoded()),
            Base64.getEncoder().encodeToString(kp.getPublic().getEncoded())
        );
        JsonMapper mapper = JsonMapper.builder().build();
        PromotionBundleService service = new PromotionBundleService(recordRepo, signer, gateway, mapper, "HML", CLOCK);

        when(gateway.loadPublishedSnapshot("NATIVE", "credito", 2))
            .thenReturn(new ExportableSnapshot(Map.of("engineKey", "credito", "name", "Credito"), List.of("conn-1"), List.of("ml-1:1")));
        when(recordRepo.save(any())).thenAnswer(i -> i.getArgument(0));
        when(gateway.findMissingConnectorKeys("default", List.of("conn-1"))).thenReturn(List.of());
        when(gateway.findMissingMlModelRefs("default", List.of("ml-1:1"))).thenReturn(List.of());
        when(gateway.requiresFourEyes("NATIVE", "credito")).thenReturn(false);
        when(gateway.publishCurrentDraft(anyString(), anyString(), anyString(), anyString(), anyString(), anyString(), anyString())).thenReturn(3);

        ActorPrincipal actor = new ActorPrincipal("alice", "Alice", EnumSet.of(PlatformRole.ADMIN));
        PromotionBundleManifest bundle = service.exportBundle("NATIVE", "credito", 2, "alice");
        assertThat(bundle.signatureAlgorithm()).isEqualTo("ED25519");

        PromotionRecord importedDraft = service.importBundle(bundle, PromotionImportMode.AS_DRAFT, "idemp-1", "Promo", actor, "corr-1");
        assertThat(importedDraft.status()).isEqualTo("APPLIED_AS_DRAFT");
        verify(gateway).applyDraftFromBundle("NATIVE", "credito", bundle.payload(), "alice");

        when(recordRepo.findByTenantAndIdempotencyKey("default", "idemp-1")).thenReturn(Optional.of(importedDraft));
        PromotionRecord idempHit = service.importBundle(bundle, PromotionImportMode.PROMOTE, "idemp-1", "Promo", actor, "corr-dup");
        assertThat(idempHit).isEqualTo(importedDraft);

        PromotionRecord importedNullMode = service.importBundle(bundle, null, "   ", null, actor, "corr-null");
        assertThat(importedNullMode.mode()).isEqualTo(PromotionImportMode.AS_DRAFT);
        assertThat(importedNullMode.idempotencyKey()).isNull();

        PromotionRecord promoted = service.importBundle(bundle, PromotionImportMode.PROMOTE, "idemp-2", "Promo", actor, "corr-2");
        assertThat(promoted.status()).isEqualTo("PROMOTED");
        assertThat(promoted.targetVersionNumber()).isEqualTo(3);

        PromotionRecord promotedNoIdemp = service.importBundle(bundle, PromotionImportMode.PROMOTE, null, "", actor, "corr-2b");
        assertThat(promotedNoIdemp.status()).isEqualTo("PROMOTED");

        when(gateway.requiresFourEyes("NATIVE", "credito")).thenReturn(true);
        when(gateway.createPromoteBundleChangeRequest(anyString(), anyString(), anyString(), anyString(), any(), any())).thenReturn("cr-99");
        PromotionRecord pending = service.importBundle(bundle, PromotionImportMode.PROMOTE, "idemp-3", "Promo", actor, "corr-3");
        assertThat(pending.status()).isEqualTo("PENDING_APPROVAL");
        assertThat(pending.changeRequestId()).isEqualTo("cr-99");

        // executeApprovedBundlePromotion and listHistory
        ChangeRequest cr = new ChangeRequest(
            "cr-99", "NATIVE", "credito", ChangeRequestType.PROMOTE_BUNDLE,
            ChangeRequestStatus.APPROVED, "alice", "Alice", "bob", "Bob",
            null, "chk", null, Map.of(), null, null, "Promo", "ok",
            null, null, 0L, CLOCK.instant(), CLOCK.instant()
        );
        assertThat(service.executeApprovedBundlePromotion(cr, actor, "corr-cr")).isEqualTo(3);
        when(recordRepo.findByTenant("default", "credito", 0, 10)).thenReturn(List.of(promoted));
        assertThat(service.listHistory("credito", 0, 10)).containsExactly(promoted);

        // null environment defaults to DEV and null payload canonicalizes to "{}"
        PromotionBundleService defaultEnvService = new PromotionBundleService(recordRepo, signer, gateway, mapper, "   ", CLOCK);
        PromotionBundleService nullEnvService = new PromotionBundleService(recordRepo, signer, gateway, mapper, null, CLOCK);
        when(gateway.loadPublishedSnapshot("NATIVE", "vazio", 1)).thenReturn(new ExportableSnapshot(null, List.of(), List.of()));
        PromotionBundleManifest emptyBundle = defaultEnvService.exportBundle("NATIVE", "vazio", 1, "alice");
        assertThat(emptyBundle.sourceEnvironment()).isEqualTo("DEV");
        assertThat(emptyBundle.checksumSha256()).isEqualTo(PromotionBundleCrypto.computeCanonicalSha256("{}"));
        assertThat(nullEnvService.exportBundle("NATIVE", "vazio", 1, "alice").sourceEnvironment()).isEqualTo("DEV");

        // Tampered checksum
        PromotionBundleManifest badChecksum = new PromotionBundleManifest(
            bundle.schemaVersion(), bundle.bundleId(), bundle.sourceEnvironment(), bundle.sourceTenantId(),
            bundle.engineType(), bundle.engineKey(), bundle.versionNumber(), bundle.exportedAt(), bundle.exportedBy(),
            bundle.payload(), bundle.requiredConnectorKeys(), bundle.requiredMlModelRefs(),
            "0000", bundle.signatureAlgorithm(), bundle.signatureBase64(), bundle.signingKeyId()
        );
        assertThatThrownBy(() -> service.importBundle(badChecksum, PromotionImportMode.AS_DRAFT, null, "", actor, "c"))
            .isInstanceOf(BundleChecksumMismatchException.class)
            .satisfies(e -> assertThat(((BundleChecksumMismatchException) e).getCode()).isEqualTo("CHECKSUM_MISMATCH"));

        // Tampered signature
        PromotionBundleManifest badSig = new PromotionBundleManifest(
            bundle.schemaVersion(), bundle.bundleId(), bundle.sourceEnvironment(), bundle.sourceTenantId(),
            bundle.engineType(), bundle.engineKey(), bundle.versionNumber(), bundle.exportedAt(), bundle.exportedBy(),
            bundle.payload(), bundle.requiredConnectorKeys(), bundle.requiredMlModelRefs(),
            bundle.checksumSha256(), bundle.signatureAlgorithm(), "AAAA", bundle.signingKeyId()
        );
        assertThatThrownBy(() -> service.importBundle(badSig, PromotionImportMode.AS_DRAFT, null, "", actor, "c"))
            .isInstanceOf(InvalidBundleSignatureException.class)
            .satisfies(e -> assertThat(((InvalidBundleSignatureException) e).getCode()).isEqualTo("SIGNATURE_INVALID"));

        // Missing dependency (connector and ML model)
        when(gateway.findMissingConnectorKeys("default", List.of("conn-1"))).thenReturn(List.of("conn-1"));
        assertThatThrownBy(() -> service.importBundle(bundle, PromotionImportMode.AS_DRAFT, null, "", actor, "c"))
            .isInstanceOf(MissingBundleDependencyException.class)
            .satisfies(e -> assertThat(((MissingBundleDependencyException) e).getCode()).isEqualTo("MISSING_BUNDLE_DEPENDENCY"));

        when(gateway.findMissingConnectorKeys("default", List.of("conn-1"))).thenReturn(List.of());
        when(gateway.findMissingMlModelRefs("default", List.of("ml-1:1"))).thenReturn(List.of("ml-1:1"));
        assertThatThrownBy(() -> service.importBundle(bundle, PromotionImportMode.AS_DRAFT, null, "", actor, "c"))
            .isInstanceOf(MissingBundleDependencyException.class);

        assertThat(new PromotionBundleNotFoundException("x").getCode()).isEqualTo("PROMOTION_BUNDLE_NOT_FOUND");
    }

    @Test
    void shouldConfigureGitOpsValidateWebhookHmacAndDeduplicateCommitSha() throws Exception {
        GitOpsConfigRepositoryPort configRepo = mock(GitOpsConfigRepositoryPort.class);
        GitOpsSyncRunRepositoryPort runRepo = mock(GitOpsSyncRunRepositoryPort.class);
        GitOpsSecretResolverPort secretResolver = mock(GitOpsSecretResolverPort.class);
        GitOpsArtifactApplierPort applier = mock(GitOpsArtifactApplierPort.class);

        when(configRepo.save(any())).thenAnswer(i -> {
            GitOpsConfig c = i.getArgument(0);
            return new GitOpsConfig("cfg-1", c.tenantId(), c.repositoryUrl(), c.branch(), c.pathPrefix(),
                c.webhookSecretEnvVarName(), c.autoCreateChangeRequest(), c.enabled(), c.updatedBy(), c.version(), c.updatedAt());
        });
        when(runRepo.save(any())).thenAnswer(i -> i.getArgument(0));

        GitOpsService service = new GitOpsService(configRepo, runRepo, secretResolver, applier, false, CLOCK);
        GitOpsConfig cfg = service.upsertConfig(
            "tenant-a",
            new UpsertGitOpsConfigCommand("https://example.com/repo.git", "main", "rules/", "GITOPS_WEBHOOK_SECRET", true, true),
            "admin"
        );
        assertThat(cfg.id()).isEqualTo("cfg-1");

        assertThatThrownBy(() -> service.upsertConfig(
            "tenant-a",
            new UpsertGitOpsConfigCommand("https://example.com/repo.git", "main", "", "bad-secret", false, true),
            "admin"
        )).isInstanceOf(InvalidGitOpsConfigException.class)
          .satisfies(e -> assertThat(((InvalidGitOpsConfigException) e).getCode()).isEqualTo("INVALID_GITOPS_CONFIG"));
        assertThatThrownBy(() -> service.upsertConfig("tenant-a", null, "admin")).isInstanceOf(InvalidGitOpsConfigException.class);
        assertThatThrownBy(() -> service.upsertConfig(
            "tenant-a",
            new UpsertGitOpsConfigCommand("https://example.com/repo.git", "   ", "", "GITOPS_WEBHOOK_SECRET", false, true),
            "admin"
        )).isInstanceOf(InvalidGitOpsConfigException.class);
        assertThatThrownBy(() -> service.upsertConfig(
            "tenant-a",
            new UpsertGitOpsConfigCommand("http://169.254.169.254/latest", "main", "", "GITOPS_WEBHOOK_SECRET", false, true),
            "admin"
        )).isInstanceOf(InvalidGitOpsConfigException.class);
        GitOpsConfig cfgNullPrefix = service.upsertConfig(
            "tenant-a",
            new UpsertGitOpsConfigCommand("https://example.com/repo.git", "main", null, "GITOPS_WEBHOOK_SECRET", true, true),
            "admin"
        );
        assertThat(cfgNullPrefix.pathPrefix()).isEmpty();

        when(configRepo.findById("cfg-missing")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.handleWebhook("cfg-missing", new byte[0], "sha256=x", null))
            .isInstanceOf(GitOpsConfigNotFoundException.class);

        when(configRepo.findById("cfg-1")).thenReturn(Optional.of(cfg));
        when(secretResolver.resolveEnvVar("GITOPS_WEBHOOK_SECRET")).thenReturn(Optional.empty());
        byte[] body = "{\"commitSha\":\"abc123\"}".getBytes(StandardCharsets.UTF_8);
        assertThatThrownBy(() -> service.handleWebhook("cfg-1", body, "sha256=wrong", null))
            .isInstanceOf(InvalidWebhookSignatureException.class);

        when(secretResolver.resolveEnvVar("GITOPS_WEBHOOK_SECRET")).thenReturn(Optional.of("top-secret"));
        assertThatThrownBy(() -> service.handleWebhook("cfg-1", body, "sha256=wrong", new GitOpsWebhookPayload("abc123", "main", "bot", List.of())))
            .isInstanceOf(InvalidWebhookSignatureException.class)
            .satisfies(e -> assertThat(((InvalidWebhookSignatureException) e).getCode()).isEqualTo("INVALID_WEBHOOK_SIGNATURE"));

        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec("top-secret".getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String sig = "sha256=" + HexFormat.of().formatHex(mac.doFinal(body));

        assertThatThrownBy(() -> service.handleWebhook("cfg-1", body, sig, null))
            .isInstanceOf(InvalidGitOpsConfigException.class);
        assertThatThrownBy(() -> service.handleWebhook("cfg-1", body, sig, new GitOpsWebhookPayload("   ", "main", "bot", List.of())))
            .isInstanceOf(InvalidGitOpsConfigException.class);

        when(runRepo.findByConfigAndCommitSha("cfg-1", "abc123")).thenReturn(Optional.empty());
        when(applier.applyAsDraft(anyString(), any(), anyBoolean(), anyString(), anyString()))
            .thenReturn(new ApplyResult(true, "cr-1"));

        GitOpsSyncRun run = service.handleWebhook(
            "cfg-1", body, sig,
            new GitOpsWebhookPayload("abc123", null, null, List.of(
                new GitOpsFileChange("rules/credito.json", "{}"),
                new GitOpsFileChange("docs/readme.md", "ignored"),
                new GitOpsFileChange(null, "ignored")
            ))
        );
        assertThat(run.status()).isEqualTo("APPLIED");
        assertThat(run.branch()).isEqualTo("main");
        assertThat(run.appliedFiles()).containsExactly("rules/credito.json");
        assertThat(run.createdChangeRequestIds()).containsExactly("cr-1");

        // applier false/null CR and exception handling
        when(runRepo.findByConfigAndCommitSha("cfg-1", "def456")).thenReturn(Optional.empty());
        when(applier.applyAsDraft(anyString(), any(), anyBoolean(), anyString(), eq("def456")))
            .thenReturn(new ApplyResult(false, null));
        GitOpsSyncRun noopRun = service.handleWebhook(
            "cfg-1", body, sig,
            new GitOpsWebhookPayload("def456", "main", "bot", List.of(new GitOpsFileChange("rules/noop.json", "{}")))
        );
        assertThat(noopRun.appliedFiles()).isEmpty();
        assertThat(noopRun.createdChangeRequestIds()).isEmpty();

        when(runRepo.findByConfigAndCommitSha("cfg-1", "err789")).thenReturn(Optional.empty());
        when(applier.applyAsDraft(anyString(), any(), anyBoolean(), anyString(), eq("err789")))
            .thenThrow(new RuntimeException("boom"));
        GitOpsSyncRun failedRun = service.handleWebhook(
            "cfg-1", body, sig,
            new GitOpsWebhookPayload("err789", "main", "bot", List.of(new GitOpsFileChange("rules/err.json", "{}")))
        );
        assertThat(failedRun.status()).isEqualTo("FAILED");
        assertThat(failedRun.errorMessage()).contains("boom");

        // disabled config
        GitOpsConfig disabledCfg = new GitOpsConfig("cfg-dis", "tenant-a", "https://example.com/repo.git", "main", "", "GITOPS_WEBHOOK_SECRET", false, false, "admin", 0L, CLOCK.instant());
        when(configRepo.findById("cfg-dis")).thenReturn(Optional.of(disabledCfg));
        when(runRepo.findByConfigAndCommitSha("cfg-dis", "dis1")).thenReturn(Optional.empty());
        GitOpsSyncRun skippedRun = service.handleWebhook("cfg-dis", body, sig, new GitOpsWebhookPayload("dis1", "main", "bot", List.of()));
        assertThat(skippedRun.status()).isEqualTo("SKIPPED_DISABLED");

        when(runRepo.findByConfigAndCommitSha("cfg-1", "abc123")).thenReturn(Optional.of(run));
        GitOpsSyncRun dup = service.handleWebhook("cfg-1", body, sig, new GitOpsWebhookPayload("abc123", "main", "bot", List.of()));
        assertThat(dup.status()).isEqualTo("DUPLICATE_IGNORED");

        when(configRepo.findByTenantId("tenant-a")).thenReturn(Optional.of(cfg));
        assertThat(service.getConfig("tenant-a")).isEqualTo(cfg);
        when(runRepo.findByTenant("tenant-a", 10)).thenReturn(List.of(run));
        assertThat(service.listSyncRuns("tenant-a", 10)).containsExactly(run);

        when(configRepo.findByTenantId("missing")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getConfig("missing"))
            .isInstanceOf(GitOpsConfigNotFoundException.class)
            .satisfies(e -> assertThat(((GitOpsConfigNotFoundException) e).getCode()).isEqualTo("GITOPS_CONFIG_NOT_FOUND"));
    }
}
