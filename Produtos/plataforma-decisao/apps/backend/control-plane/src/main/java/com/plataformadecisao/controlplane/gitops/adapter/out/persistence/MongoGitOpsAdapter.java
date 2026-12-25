package com.plataformadecisao.controlplane.gitops.adapter.out.persistence;

import com.plataformadecisao.controlplane.gitops.domain.model.GitOpsModels.GitOpsConfig;
import com.plataformadecisao.controlplane.gitops.domain.model.GitOpsModels.GitOpsSyncRun;
import com.plataformadecisao.controlplane.gitops.domain.port.out.GitOpsPorts.GitOpsConfigRepositoryPort;
import com.plataformadecisao.controlplane.gitops.domain.port.out.GitOpsPorts.GitOpsSyncRunRepositoryPort;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

@Repository
public class MongoGitOpsAdapter implements GitOpsConfigRepositoryPort, GitOpsSyncRunRepositoryPort {

    private final MongoTemplate mongoTemplate;

    public MongoGitOpsAdapter(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Document("gitops_configs")
    public static class GitOpsConfigDoc {
        @Id public String id;
        @Indexed(name = "idx_gitops_tenant_unique", unique = true) public String tenantId;
        public String repositoryUrl;
        public String branch;
        public String pathPrefix;
        public String webhookSecretEnvVarName;
        public boolean autoCreateChangeRequest;
        public boolean enabled;
        public String updatedBy;
        @Version public Long version;
        public Instant updatedAt;
    }

    @Document("gitops_sync_runs")
    @CompoundIndex(name = "idx_gitops_runs_cfg_commit", def = "{'configId': 1, 'commitSha': 1}", unique = true)
    @CompoundIndex(name = "idx_gitops_runs_tenant_time", def = "{'tenantId': 1, 'receivedAt': -1}")
    public static class GitOpsSyncRunDoc {
        @Id public String id;
        public String configId;
        public String tenantId;
        public String commitSha;
        public String branch;
        public String status;
        public List<String> appliedFiles;
        public List<String> createdChangeRequestIds;
        public String errorMessage;
        public Instant receivedAt;
    }

    @Override
    public GitOpsConfig save(GitOpsConfig c) {
        GitOpsConfigDoc d = new GitOpsConfigDoc();
        d.id = c.id();
        d.tenantId = c.tenantId();
        d.repositoryUrl = c.repositoryUrl();
        d.branch = c.branch();
        d.pathPrefix = c.pathPrefix();
        d.webhookSecretEnvVarName = c.webhookSecretEnvVarName();
        d.autoCreateChangeRequest = c.autoCreateChangeRequest();
        d.enabled = c.enabled();
        d.updatedBy = c.updatedBy();
        d.version = c.version();
        d.updatedAt = c.updatedAt();
        return toConfig(mongoTemplate.save(d));
    }

    @Override
    public Optional<GitOpsConfig> findByTenantId(String tenantId) {
        GitOpsConfigDoc doc = mongoTemplate.findOne(
            Query.query(Criteria.where("tenantId").is(tenantId)),
            GitOpsConfigDoc.class
        );
        return doc == null ? Optional.empty() : Optional.of(toConfig(doc));
    }

    @Override
    public Optional<GitOpsConfig> findById(String id) {
        GitOpsConfigDoc doc = mongoTemplate.findById(id, GitOpsConfigDoc.class);
        return doc == null ? Optional.empty() : Optional.of(toConfig(doc));
    }

    @Override
    public GitOpsSyncRun save(GitOpsSyncRun r) {
        GitOpsSyncRunDoc d = new GitOpsSyncRunDoc();
        d.id = r.id();
        d.configId = r.configId();
        d.tenantId = r.tenantId();
        d.commitSha = r.commitSha();
        d.branch = r.branch();
        d.status = r.status();
        d.appliedFiles = r.appliedFiles();
        d.createdChangeRequestIds = r.createdChangeRequestIds();
        d.errorMessage = r.errorMessage();
        d.receivedAt = r.receivedAt();
        return toRun(mongoTemplate.save(d));
    }

    @Override
    public Optional<GitOpsSyncRun> findByConfigAndCommitSha(String configId, String commitSha) {
        GitOpsSyncRunDoc doc = mongoTemplate.findOne(
            Query.query(Criteria.where("configId").is(configId).and("commitSha").is(commitSha)),
            GitOpsSyncRunDoc.class
        );
        return doc == null ? Optional.empty() : Optional.of(toRun(doc));
    }

    @Override
    public List<GitOpsSyncRun> findByTenant(String tenantId, int limit) {
        Query q = Query.query(Criteria.where("tenantId").is(tenantId))
            .with(Sort.by(Sort.Direction.DESC, "receivedAt"))
            .limit(limit);
        return mongoTemplate.find(q, GitOpsSyncRunDoc.class).stream().map(this::toRun).toList();
    }

    private GitOpsConfig toConfig(GitOpsConfigDoc d) {
        return new GitOpsConfig(
            d.id, d.tenantId, d.repositoryUrl, d.branch, d.pathPrefix,
            d.webhookSecretEnvVarName, d.autoCreateChangeRequest, d.enabled,
            d.updatedBy, d.version, d.updatedAt
        );
    }

    private GitOpsSyncRun toRun(GitOpsSyncRunDoc d) {
        return new GitOpsSyncRun(
            d.id, d.configId, d.tenantId, d.commitSha, d.branch, d.status,
            d.appliedFiles, d.createdChangeRequestIds, d.errorMessage, d.receivedAt
        );
    }
}
