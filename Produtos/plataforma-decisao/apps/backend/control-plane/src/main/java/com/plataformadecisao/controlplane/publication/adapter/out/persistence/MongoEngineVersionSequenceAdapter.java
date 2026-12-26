package com.plataformadecisao.controlplane.publication.adapter.out.persistence;

import com.plataformadecisao.controlplane.engine.domain.exception.EngineNotFoundException;
import com.plataformadecisao.controlplane.publication.domain.port.out.EngineVersionSequencePort;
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
 * Alocação atômica de número sequencial de versão via {@code $inc} + {@code $max} em {@code engines}
 * e atualização não destrutiva de {@code basedOnVersion} em {@code rule_drafts} sem incrementar {@code @Version}.
 */
@Component
public class MongoEngineVersionSequenceAdapter implements EngineVersionSequencePort {

    private static final String ENGINES_COLLECTION = "engines";
    private static final String DRAFTS_COLLECTION = "rule_drafts";

    private final MongoTemplate mongoTemplate;

    public MongoEngineVersionSequenceAdapter(MongoTemplate mongoTemplate) {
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
            ENGINES_COLLECTION
        );
        if (updated == null || updated.getInteger("publishedVersionSequence") == null) {
            throw new EngineNotFoundException(engineKey.value());
        }

        int versionNumber = updated.getInteger("publishedVersionSequence");
        mongoTemplate.updateFirst(
            engineQuery,
            new Update().max("latestPublishedVersion", versionNumber),
            ENGINES_COLLECTION
        );
        return versionNumber;
    }

    @Override
    public void updateDraftBasedOnVersion(EngineKey engineKey, int versionNumber) {
        String tenantId = TenantContextHolder.currentId();
        mongoTemplate.updateFirst(
            Query.query(Criteria.where("tenantId").is(tenantId).and("engineKey").is(engineKey.value())),
            new Update().set("basedOnVersion", versionNumber),
            DRAFTS_COLLECTION
        );
    }
}
