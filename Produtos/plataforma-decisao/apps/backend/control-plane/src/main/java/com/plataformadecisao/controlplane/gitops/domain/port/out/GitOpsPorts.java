package com.plataformadecisao.controlplane.gitops.domain.port.out;

import com.plataformadecisao.controlplane.gitops.domain.model.GitOpsModels.GitOpsConfig;
import com.plataformadecisao.controlplane.gitops.domain.model.GitOpsModels.GitOpsFileChange;
import com.plataformadecisao.controlplane.gitops.domain.model.GitOpsModels.GitOpsSyncRun;
import java.util.List;
import java.util.Optional;

public interface GitOpsPorts {

    interface GitOpsConfigRepositoryPort {
        GitOpsConfig save(GitOpsConfig config);
        Optional<GitOpsConfig> findByTenantId(String tenantId);
        Optional<GitOpsConfig> findById(String id);
    }

    interface GitOpsSyncRunRepositoryPort {
        GitOpsSyncRun save(GitOpsSyncRun run);
        Optional<GitOpsSyncRun> findByConfigAndCommitSha(String configId, String commitSha);
        List<GitOpsSyncRun> findByTenant(String tenantId, int limit);
    }

    interface GitOpsSecretResolverPort {
        Optional<String> resolveEnvVar(String envVarName);
    }

    record ApplyResult(boolean applied, String changeRequestId) {
    }

    interface GitOpsArtifactApplierPort {
        ApplyResult applyAsDraft(String tenantId, GitOpsFileChange file, boolean autoCreateChangeRequest, String actorId, String commitSha);
    }
}
