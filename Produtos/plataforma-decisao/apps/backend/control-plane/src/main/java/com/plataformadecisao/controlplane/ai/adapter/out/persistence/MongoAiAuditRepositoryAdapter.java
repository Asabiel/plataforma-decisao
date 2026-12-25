package com.plataformadecisao.controlplane.ai.adapter.out.persistence;

import com.plataformadecisao.controlplane.ai.domain.model.AiModels.AiAuthoringAuditRecord;
import com.plataformadecisao.controlplane.ai.domain.port.out.AiPorts.AiAuditRepositoryPort;
import java.time.Instant;
import java.util.List;
import org.springframework.data.annotation.Id;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

@Repository
public class MongoAiAuditRepositoryAdapter implements AiAuditRepositoryPort {

    private final MongoTemplate mongoTemplate;

    public MongoAiAuditRepositoryAdapter(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Document("ai_authoring_audit")
    @CompoundIndex(name = "idx_ai_audit_tenant_engine", def = "{'tenantId': 1, 'engineKey': 1, 'createdAt': -1}")
    public static class AiAuditDoc {
        @Id public String id;
        public String tenantId;
        public String engineType;
        public String engineKey;
        public String actionType;
        public String actorId;
        public String modelUsed;
        public String promptHashSha256;
        public String sanitizedPromptPreview;
        public int redactedPiiCount;
        public boolean validationPassed;
        public long latencyMs;
        public String status;
        @Indexed(expireAfter = "180d")
        public Instant createdAt;
    }

    @Override
    public AiAuthoringAuditRecord save(AiAuthoringAuditRecord r) {
        AiAuditDoc doc = new AiAuditDoc();
        doc.id = r.id();
        doc.tenantId = r.tenantId();
        doc.engineType = r.engineType();
        doc.engineKey = r.engineKey();
        doc.actionType = r.actionType();
        doc.actorId = r.actorId();
        doc.modelUsed = r.modelUsed();
        doc.promptHashSha256 = r.promptHashSha256();
        doc.sanitizedPromptPreview = r.sanitizedPromptPreview();
        doc.redactedPiiCount = r.redactedPiiCount();
        doc.validationPassed = r.validationPassed();
        doc.latencyMs = r.latencyMs();
        doc.status = r.status();
        doc.createdAt = r.createdAt();
        AiAuditDoc saved = mongoTemplate.save(doc);
        return toDomain(saved);
    }

    @Override
    public List<AiAuthoringAuditRecord> findByTenant(String tenantId, String engineKey, int page, int size) {
        Criteria criteria = Criteria.where("tenantId").is(tenantId);
        if (engineKey != null && !engineKey.isBlank()) {
            criteria = criteria.and("engineKey").is(engineKey.trim());
        }
        Query q = Query.query(criteria)
            .with(Sort.by(Sort.Direction.DESC, "createdAt"))
            .skip((long) page * size)
            .limit(size);
        return mongoTemplate.find(q, AiAuditDoc.class).stream().map(this::toDomain).toList();
    }

    private AiAuthoringAuditRecord toDomain(AiAuditDoc d) {
        return new AiAuthoringAuditRecord(
            d.id, d.tenantId, d.engineType, d.engineKey, d.actionType, d.actorId,
            d.modelUsed, d.promptHashSha256, d.sanitizedPromptPreview, d.redactedPiiCount,
            d.validationPassed, d.latencyMs, d.status, d.createdAt
        );
    }
}
