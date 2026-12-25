package com.plataformadecisao.controlplane.gitops.domain.model;

import java.time.Instant;
import java.util.List;

public final class GitOpsModels {

    private GitOpsModels() {
    }

    public record GitOpsConfig(
        String id,
        String tenantId,
        String repositoryUrl,
        String branch,
        String pathPrefix,
        String webhookSecretEnvVarName,
        boolean autoCreateChangeRequest,
        boolean enabled,
        String updatedBy,
        Long version,
        Instant updatedAt
    ) {
    }

    public record GitOpsFileChange(
        String path,
        String content
    ) {
    }

    public record GitOpsWebhookPayload(
        String commitSha,
        String branch,
        String actor,
        List<GitOpsFileChange> files
    ) {
    }

    public record GitOpsSyncRun(
        String id,
        String configId,
        String tenantId,
        String commitSha,
        String branch,
        String status,
        List<String> appliedFiles,
        List<String> createdChangeRequestIds,
        String errorMessage,
        Instant receivedAt
    ) {
    }
}
