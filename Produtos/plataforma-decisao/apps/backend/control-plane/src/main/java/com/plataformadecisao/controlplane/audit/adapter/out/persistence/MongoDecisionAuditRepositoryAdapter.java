package com.plataformadecisao.controlplane.audit.adapter.out.persistence;

import com.plataformadecisao.controlplane.audit.domain.model.AuditPage;
import com.plataformadecisao.controlplane.audit.domain.model.AuditSearchCriteria;
import com.plataformadecisao.controlplane.audit.domain.model.DecisionAuditEntry;
import com.plataformadecisao.controlplane.audit.domain.port.out.DecisionAuditRepositoryPort;
import java.util.List;
import java.util.Optional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

@Repository
public class MongoDecisionAuditRepositoryAdapter implements DecisionAuditRepositoryPort {

    private static final String COLLECTION = "decision_audit_logs";

    private final MongoTemplate mongoTemplate;

    public MongoDecisionAuditRepositoryAdapter(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public boolean saveIfAbsent(DecisionAuditEntry entry) {
        DecisionAuditDocument doc = toDocument(entry);
        try {
            mongoTemplate.insert(doc, COLLECTION);
            return true;
        } catch (DuplicateKeyException ignored) {
            return false;
        }
    }

    @Override
    public Optional<DecisionAuditEntry> findByDecisionId(String decisionId) {
        DecisionAuditDocument doc = mongoTemplate.findById(decisionId, DecisionAuditDocument.class, COLLECTION);
        return Optional.ofNullable(doc).map(MongoDecisionAuditRepositoryAdapter::toDomain);
    }

    @Override
    public AuditPage search(AuditSearchCriteria c) {
        Query query = new Query();
        if (hasText(c.engineType())) {
            query.addCriteria(Criteria.where("engineType").is(c.engineType().trim()));
        }
        if (hasText(c.engineKey())) {
            query.addCriteria(Criteria.where("engineKey").is(c.engineKey().trim()));
        }
        if (c.ruleVersion() != null) {
            query.addCriteria(Criteria.where("ruleVersion").is(c.ruleVersion()));
        }
        if (hasText(c.variant())) {
            query.addCriteria(Criteria.where("variant").is(c.variant().trim()));
        }
        if (hasText(c.correlationId())) {
            query.addCriteria(Criteria.where("correlationId").is(c.correlationId().trim()));
        }
        if (c.matched() != null) {
            query.addCriteria(Criteria.where("matched").is(c.matched()));
        }
        if (c.hasErrors() != null) {
            query.addCriteria(Criteria.where("hasErrors").is(c.hasErrors()));
        }
        if (c.from() != null || c.to() != null) {
            Criteria dateCriteria = Criteria.where("evaluatedAt");
            if (c.from() != null) {
                dateCriteria = dateCriteria.gte(c.from());
            }
            if (c.to() != null) {
                dateCriteria = dateCriteria.lte(c.to());
            }
            query.addCriteria(dateCriteria);
        }

        long total = mongoTemplate.count(query, DecisionAuditDocument.class, COLLECTION);
        query.with(Sort.by(Sort.Direction.DESC, "evaluatedAt"));
        query.skip((long) c.page() * c.size()).limit(c.size());
        List<DecisionAuditEntry> items = mongoTemplate.find(query, DecisionAuditDocument.class, COLLECTION).stream()
            .map(MongoDecisionAuditRepositoryAdapter::toDomain)
            .toList();
        int totalPages = c.size() == 0 ? 0 : (int) Math.ceil((double) total / c.size());
        return new AuditPage(items, c.page(), c.size(), total, totalPages);
    }

    @Override
    public List<DecisionAuditEntry> findRecentSamples(String engineType, String engineKey, int limit) {
        Query query = new Query()
            .addCriteria(Criteria.where("engineType").is(engineType))
            .addCriteria(Criteria.where("engineKey").is(engineKey))
            .with(Sort.by(Sort.Direction.DESC, "evaluatedAt"))
            .limit(limit);
        return mongoTemplate.find(query, DecisionAuditDocument.class, COLLECTION).stream()
            .map(MongoDecisionAuditRepositoryAdapter::toDomain)
            .toList();
    }

    private static DecisionAuditDocument toDocument(DecisionAuditEntry e) {
        DecisionAuditDocument doc = new DecisionAuditDocument();
        doc.setId(e.decisionId());
        doc.setCorrelationId(e.correlationId());
        doc.setEngineType(e.engineType());
        doc.setEngineKey(e.engineKey());
        doc.setRuleVersion(e.ruleVersion());
        doc.setVariant(e.variant());
        doc.setInstanceId(e.instanceId());
        doc.setMatched(e.matched());
        doc.setAppliedRuleId(e.appliedRuleId());
        doc.setHasErrors(e.hasErrors());
        doc.setEvaluationTimeMs(e.evaluationTimeMs());
        doc.setInputMasked(e.inputMasked());
        doc.setOutputMasked(e.outputMasked());
        doc.setTrace(e.trace());
        doc.setEvaluatedAt(e.evaluatedAt());
        doc.setExpiresAt(e.expiresAt());
        return doc;
    }

    private static DecisionAuditEntry toDomain(DecisionAuditDocument d) {
        return new DecisionAuditEntry(
            d.getId(), d.getCorrelationId(), d.getEngineType(), d.getEngineKey(), d.getRuleVersion(),
            d.getVariant(), d.getInstanceId(), d.isMatched(), d.getAppliedRuleId(), d.isHasErrors(),
            d.getEvaluationTimeMs(), d.getInputMasked(), d.getOutputMasked(), d.getTrace(),
            d.getEvaluatedAt(), d.getExpiresAt()
        );
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
