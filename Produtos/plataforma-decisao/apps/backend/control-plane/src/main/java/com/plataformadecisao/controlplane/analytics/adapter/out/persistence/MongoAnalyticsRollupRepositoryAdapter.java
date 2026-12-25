package com.plataformadecisao.controlplane.analytics.adapter.out.persistence;

import com.plataformadecisao.controlplane.analytics.domain.model.AnalyticsRollup;
import com.plataformadecisao.controlplane.analytics.domain.port.AnalyticsRollupRepositoryPort;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
public class MongoAnalyticsRollupRepositoryAdapter implements AnalyticsRollupRepositoryPort {

    private final MongoTemplate mongoTemplate;

    public MongoAnalyticsRollupRepositoryAdapter(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public boolean tryMarkProcessed(String decisionId, Instant expiresAt) {
        try {
            mongoTemplate.insert(new AnalyticsProcessedEventDocument(decisionId, expiresAt));
            return true;
        } catch (DuplicateKeyException ex) {
            return false;
        }
    }

    @Override
    public void incrementRollup(
            String rollupId,
            String engineType,
            String engineKey,
            int ruleVersion,
            Instant bucketStart,
            boolean shadow,
            boolean matched,
            boolean hasErrors,
            double latencyMs,
            String ruleId,
            Map<String, String> categoricalOutputs,
            Instant expiresAt
    ) {
        Query query = Query.query(Criteria.where("_id").is(rollupId));
        Update update = new Update()
                .setOnInsert("engineType", engineType)
                .setOnInsert("engineKey", engineKey)
                .setOnInsert("ruleVersion", ruleVersion)
                .setOnInsert("bucketStart", bucketStart)
                .setOnInsert("expiresAt", expiresAt);

        if (shadow) {
            update.inc("shadowCount", 1L);
        } else {
            update.inc("totalCount", 1L);
            if (matched) {
                update.inc("matchedCount", 1L);
            } else {
                update.inc("unmatchedCount", 1L);
            }
            if (hasErrors) {
                update.inc("errorCount", 1L);
            }
            update.inc("latencySumMs", latencyMs);
            if (ruleId != null && !ruleId.isBlank()) {
                update.inc("ruleHitCounts." + sanitizeMongoKey(ruleId), 1L);
            }
            if (categoricalOutputs != null) {
                categoricalOutputs.forEach((field, bucket) ->
                        update.inc("outputDistributions." + sanitizeMongoKey(field) + "." + sanitizeMongoKey(bucket), 1L));
            }
        }
        mongoTemplate.upsert(query, update, AnalyticsRollupDocument.class);
    }

    @Override
    public List<AnalyticsRollup> findByEngineAndRange(
            String engineType,
            String engineKey,
            Instant fromInclusive,
            Instant toExclusive,
            Integer ruleVersion
    ) {
        Criteria criteria = Criteria.where("engineType").is(engineType)
                .and("engineKey").is(engineKey)
                .and("bucketStart").gte(fromInclusive).lt(toExclusive);
        if (ruleVersion != null) {
            criteria = criteria.and("ruleVersion").is(ruleVersion);
        }
        Query query = Query.query(criteria).with(Sort.by(Sort.Direction.ASC, "bucketStart"));
        return mongoTemplate.find(query, AnalyticsRollupDocument.class).stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public Optional<Instant> findLastMatchedAt(String engineType, String engineKey, String ruleId) {
        String key = "ruleHitCounts." + sanitizeMongoKey(ruleId);
        Query query = Query.query(Criteria.where("engineType").is(engineType)
                        .and("engineKey").is(engineKey)
                        .and(key).gt(0))
                .with(Sort.by(Sort.Direction.DESC, "bucketStart"))
                .limit(1);
        AnalyticsRollupDocument doc = mongoTemplate.findOne(query, AnalyticsRollupDocument.class);
        return doc == null ? Optional.empty() : Optional.ofNullable(doc.getBucketStart());
    }

    @Override
    public Map<String, Long> findOutputDistributionKeys(String rollupId, String fieldName) {
        AnalyticsRollupDocument doc = mongoTemplate.findById(rollupId, AnalyticsRollupDocument.class);
        if (doc == null || doc.getOutputDistributions() == null) {
            return Map.of();
        }
        Map<String, Long> fieldDist = doc.getOutputDistributions().get(sanitizeMongoKey(fieldName));
        return fieldDist == null ? Map.of() : fieldDist;
    }

    private AnalyticsRollup toDomain(AnalyticsRollupDocument doc) {
        return new AnalyticsRollup(
                doc.getId(),
                doc.getEngineType(),
                doc.getEngineKey(),
                doc.getRuleVersion(),
                doc.getBucketStart(),
                doc.getTotalCount(),
                doc.getShadowCount(),
                doc.getMatchedCount(),
                doc.getUnmatchedCount(),
                doc.getErrorCount(),
                doc.getLatencySumMs(),
                doc.getRuleHitCounts(),
                doc.getOutputDistributions(),
                doc.getExpiresAt()
        );
    }

    private static String sanitizeMongoKey(String key) {
        return key.replace('.', '_').replace('$', '_');
    }
}
