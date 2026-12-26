package com.plataformadecisao.controlplane.kiedmn.adapter.out.persistence;

import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieEngineNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieEngineVersionSequencePort;
import com.plataformadecisao.controlplane.tenant.application.service.TenantContextHolder;
import com.plataformadecisao.core.engine.EngineKey;
import java.time.Instant;
import org.bson.Document;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Component;

/**
 * Alocação atômica sequencial de versões DMN via {@code $inc} + {@code $max} em {@code kie_engines}
 * e marcação não destrutiva de {@code basedOnVersion} em {@code kie_drafts} sem incrementar {@code @Version}.
 */
@Component
public class MongoKieEngineVersionSequenceAdapter implements KieEngineVersionSequencePort {

    private static final String KIE_ENGINES_COLLECTION = "kie_engines";
    private static final String KIE_DRAFTS_COLLECTION = "kie_drafts";

    private final MongoTemplate mongoTemplate;

    public MongoKieEngineVersionSequenceAdapter(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public int allocateNextVersionAndMarkPublished(EngineKey engineKey, Instant updatedAt) {
        String tenantId = TenantContextHolder.currentId();
        Query engineQuery = Query.query(
            Criteria.where("tenantId").is(tenantId).and("engineKey").is(engineKey.value())
        );
        Update incrementUpdate = new Update()
            .inc("publishedVersionSequence", 1)
            .set("updatedAt", updatedAt);

        Document updated = mongoTemplate.findAndModify(
            engineQuery,
            incrementUpdate,
            FindAndModifyOptions.options().returnNew(true),
            Document.class,
            KIE_ENGINES_COLLECTION
        );
        if (updated == null || updated.getInteger("publishedVersionSequence") == null) {
            throw new KieEngineNotFoundException(engineKey.value());
        }

        int versionNumber = updated.getInteger("publishedVersionSequence");
        mongoTemplate.updateFirst(
            engineQuery,
            new Update().max("latestPublishedVersion", versionNumber),
            KIE_ENGINES_COLLECTION
        );
        return versionNumber;
    }

    @Override
    public void updateDraftBasedOnVersion(EngineKey engineKey, int versionNumber) {
        String tenantId = TenantContextHolder.currentId();
        mongoTemplate.updateFirst(
            Query.query(Criteria.where("tenantId").is(tenantId).and("engineKey").is(engineKey.value())),
            new Update().set("basedOnVersion", versionNumber),
            KIE_DRAFTS_COLLECTION
        );
    }
}
