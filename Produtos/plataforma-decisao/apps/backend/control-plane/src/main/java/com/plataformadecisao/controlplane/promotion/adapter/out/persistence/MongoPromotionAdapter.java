package com.plataformadecisao.controlplane.promotion.adapter.out.persistence;

import com.plataformadecisao.controlplane.promotion.domain.model.PromotionModels.PromotionImportMode;
import com.plataformadecisao.controlplane.promotion.domain.model.PromotionModels.PromotionRecord;
import com.plataformadecisao.controlplane.promotion.domain.port.out.PromotionPorts.PromotionRecordRepositoryPort;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.annotation.Id;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

@Repository
public class MongoPromotionAdapter implements PromotionRecordRepositoryPort {

    private final MongoTemplate mongoTemplate;

    public MongoPromotionAdapter(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Document("promotion_bundles")
    @CompoundIndex(name = "idx_promotions_tenant_engine", def = "{'tenantId': 1, 'engineKey': 1, 'importedAt': -1}")
    @CompoundIndex(name = "idx_promotions_tenant_idemp", def = "{'tenantId': 1, 'idempotencyKey': 1}")
    public static class PromotionDoc {
        @Id public String id;
        public String bundleId;
        public String tenantId;
        public String sourceEnvironment;
        public String targetEnvironment;
        public String engineType;
        public String engineKey;
        public int sourceVersionNumber;
        public Integer targetVersionNumber;
        public String mode;
        public String status;
        public String changeRequestId;
        public String checksumSha256;
        public String signatureAlgorithm;
        public String importedBy;
        public String idempotencyKey;
        public Instant importedAt;
    }

    @Override
    public PromotionRecord save(PromotionRecord r) {
        PromotionDoc d = new PromotionDoc();
        d.id = r.id();
        d.bundleId = r.bundleId();
        d.tenantId = r.tenantId();
        d.sourceEnvironment = r.sourceEnvironment();
        d.targetEnvironment = r.targetEnvironment();
        d.engineType = r.engineType();
        d.engineKey = r.engineKey();
        d.sourceVersionNumber = r.sourceVersionNumber();
        d.targetVersionNumber = r.targetVersionNumber();
        d.mode = r.mode().name();
        d.status = r.status();
        d.changeRequestId = r.changeRequestId();
        d.checksumSha256 = r.checksumSha256();
        d.signatureAlgorithm = r.signatureAlgorithm();
        d.importedBy = r.importedBy();
        d.idempotencyKey = r.idempotencyKey();
        d.importedAt = r.importedAt();
        return toDomain(mongoTemplate.save(d));
    }

    @Override
    public Optional<PromotionRecord> findByTenantAndIdempotencyKey(String tenantId, String idempotencyKey) {
        PromotionDoc doc = mongoTemplate.findOne(
            Query.query(Criteria.where("tenantId").is(tenantId).and("idempotencyKey").is(idempotencyKey)),
            PromotionDoc.class
        );
        return doc == null ? Optional.empty() : Optional.of(toDomain(doc));
    }

    @Override
    public List<PromotionRecord> findByTenant(String tenantId, String engineKey, int page, int size) {
        Criteria c = Criteria.where("tenantId").is(tenantId);
        if (engineKey != null && !engineKey.isBlank()) {
            c = c.and("engineKey").is(engineKey.trim());
        }
        Query q = Query.query(c)
            .with(Sort.by(Sort.Direction.DESC, "importedAt"))
            .skip((long) page * size)
            .limit(size);
        return mongoTemplate.find(q, PromotionDoc.class).stream().map(this::toDomain).toList();
    }

    private PromotionRecord toDomain(PromotionDoc d) {
        return new PromotionRecord(
            d.id, d.bundleId, d.tenantId, d.sourceEnvironment, d.targetEnvironment,
            d.engineType, d.engineKey, d.sourceVersionNumber, d.targetVersionNumber,
            PromotionImportMode.valueOf(d.mode), d.status, d.changeRequestId,
            d.checksumSha256, d.signatureAlgorithm, d.importedBy, d.idempotencyKey, d.importedAt
        );
    }
}
