package com.plataformadecisao.controlplane.audit.adapter.out.persistence;

import jakarta.annotation.PostConstruct;
import java.time.Duration;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.IndexOperations;
import org.springframework.stereotype.Component;

/**
 * Garante índices de busca e TTL dinâmico ({@code expireAfterSeconds = 0} sobre {@code expiresAt})
 * em {@code decision_audit_logs} (US-024, RN-025).
 */
@Component
public class AuditIndexConfig {

    private final MongoTemplate mongoTemplate;

    public AuditIndexConfig(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @PostConstruct
    void ensureIndexes() {
        IndexOperations ops = mongoTemplate.indexOps("decision_audit_logs");
        ops.createIndex(new Index().on("correlationId", Sort.Direction.ASC).named("idx_audit_correlation_id"));
        ops.createIndex(new Index()
            .on("engineType", Sort.Direction.ASC)
            .on("engineKey", Sort.Direction.ASC)
            .on("evaluatedAt", Sort.Direction.DESC)
            .named("idx_audit_engine_evaluated_at"));
        ops.createIndex(new Index()
            .on("engineType", Sort.Direction.ASC)
            .on("engineKey", Sort.Direction.ASC)
            .on("ruleVersion", Sort.Direction.ASC)
            .on("evaluatedAt", Sort.Direction.DESC)
            .named("idx_audit_engine_version_evaluated_at"));
        ops.createIndex(new Index()
            .on("expiresAt", Sort.Direction.ASC)
            .expire(Duration.ZERO)
            .named("idx_audit_expires_at_ttl"));
    }
}
