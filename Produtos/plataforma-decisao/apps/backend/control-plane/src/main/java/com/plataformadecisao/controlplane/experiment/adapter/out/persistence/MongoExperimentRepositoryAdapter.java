package com.plataformadecisao.controlplane.experiment.adapter.out.persistence;

import com.plataformadecisao.controlplane.experiment.adapter.out.persistence.ExperimentDocument.DispatchSubdocument;
import com.plataformadecisao.controlplane.experiment.domain.exception.ExperimentExceptions.ExperimentAlreadyActiveException;
import com.plataformadecisao.controlplane.experiment.domain.exception.ExperimentExceptions.ExperimentConcurrencyException;
import com.plataformadecisao.controlplane.experiment.domain.model.Experiment;
import com.plataformadecisao.controlplane.experiment.domain.model.ExperimentDispatch;
import com.plataformadecisao.controlplane.experiment.domain.model.ShadowComparison;
import com.plataformadecisao.controlplane.experiment.domain.port.out.ExperimentRepositoryPort;
import com.plataformadecisao.core.experiment.ExperimentMode;
import com.plataformadecisao.core.experiment.ExperimentStatus;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Repository;

@Repository
public class MongoExperimentRepositoryAdapter implements ExperimentRepositoryPort {

    private static final String EXP_COLLECTION = "experiment_policies";
    private static final String SHADOW_COLLECTION = "shadow_comparisons";

    private final MongoTemplate mongoTemplate;

    public MongoExperimentRepositoryAdapter(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public Experiment insert(Experiment experiment) {
        try {
            ExperimentDocument saved = mongoTemplate.insert(toDocument(experiment), EXP_COLLECTION);
            return toDomain(saved);
        } catch (DuplicateKeyException ex) {
            throw new ExperimentAlreadyActiveException(experiment.engineType(), experiment.engineKey());
        }
    }

    @Override
    public Experiment save(Experiment experiment) {
        try {
            ExperimentDocument saved = mongoTemplate.save(toDocument(experiment), EXP_COLLECTION);
            return toDomain(saved);
        } catch (OptimisticLockingFailureException ex) {
            throw new ExperimentConcurrencyException(experiment.id());
        }
    }

    @Override
    public Optional<Experiment> findById(String id) {
        return Optional.ofNullable(mongoTemplate.findById(id, ExperimentDocument.class, EXP_COLLECTION))
            .map(MongoExperimentRepositoryAdapter::toDomain);
    }

    @Override
    public Optional<Experiment> findActive(String engineType, String engineKey) {
        Query q = new Query()
            .addCriteria(Criteria.where("engineType").is(engineType))
            .addCriteria(Criteria.where("engineKey").is(engineKey))
            .addCriteria(Criteria.where("status").is(ExperimentStatus.ACTIVE.name()));
        return Optional.ofNullable(mongoTemplate.findOne(q, ExperimentDocument.class, EXP_COLLECTION))
            .map(MongoExperimentRepositoryAdapter::toDomain);
    }

    @Override
    public List<Experiment> findByEngine(String engineType, String engineKey, int page, int size) {
        Query q = new Query()
            .addCriteria(Criteria.where("engineType").is(engineType))
            .addCriteria(Criteria.where("engineKey").is(engineKey))
            .with(Sort.by(Sort.Direction.DESC, "createdAt"))
            .skip((long) page * size)
            .limit(size);
        return mongoTemplate.find(q, ExperimentDocument.class, EXP_COLLECTION).stream()
            .map(MongoExperimentRepositoryAdapter::toDomain)
            .toList();
    }

    @Override
    public long countByEngine(String engineType, String engineKey) {
        Query q = new Query()
            .addCriteria(Criteria.where("engineType").is(engineType))
            .addCriteria(Criteria.where("engineKey").is(engineKey));
        return mongoTemplate.count(q, ExperimentDocument.class, EXP_COLLECTION);
    }

    @Override
    public List<Experiment> claimPendingForRelay(Instant retryBefore, Instant claimUntil, String claimOwner, int batchSize) {
        List<Experiment> claimed = new ArrayList<>();
        for (int i = 0; i < batchSize; i++) {
            Query q = new Query(new Criteria().andOperator(
                Criteria.where("dispatch.status").is(ExperimentDispatch.PENDING),
                new Criteria().orOperator(
                    Criteria.where("dispatch.lastAttemptAt").isNull(),
                    Criteria.where("dispatch.lastAttemptAt").lte(retryBefore)
                ),
                new Criteria().orOperator(
                    Criteria.where("dispatch.claimUntil").isNull(),
                    Criteria.where("dispatch.claimUntil").lte(Instant.now())
                )
            ));
            Update update = new Update()
                .set("dispatch.claimUntil", claimUntil)
                .set("dispatch.claimOwner", claimOwner);
            ExperimentDocument doc = mongoTemplate.findAndModify(
                q, update, FindAndModifyOptions.options().returnNew(true), ExperimentDocument.class, EXP_COLLECTION
            );
            if (doc == null) {
                break;
            }
            claimed.add(toDomain(doc));
        }
        return claimed;
    }

    @Override
    public void markDispatchSent(String id, int attempts, Instant at) {
        Update u = new Update()
            .set("dispatch.status", ExperimentDispatch.SENT)
            .set("dispatch.attempts", attempts)
            .set("dispatch.lastAttemptAt", at)
            .set("dispatch.publishedAt", at)
            .unset("dispatch.lastError")
            .unset("dispatch.claimUntil")
            .unset("dispatch.claimOwner");
        mongoTemplate.updateFirst(Query.query(Criteria.where("_id").is(id)), u, EXP_COLLECTION);
    }

    @Override
    public void markDispatchFailed(String id, int attempts, Instant at, String error, int maxAttempts) {
        String status = attempts >= maxAttempts ? ExperimentDispatch.FAILED : ExperimentDispatch.PENDING;
        Update u = new Update()
            .set("dispatch.status", status)
            .set("dispatch.attempts", attempts)
            .set("dispatch.lastAttemptAt", at)
            .set("dispatch.lastError", error)
            .unset("dispatch.claimUntil")
            .unset("dispatch.claimOwner");
        mongoTemplate.updateFirst(Query.query(Criteria.where("_id").is(id)), u, EXP_COLLECTION);
    }

    @Override
    public boolean saveComparisonIfAbsent(ShadowComparison c) {
        ShadowComparisonDocument doc = new ShadowComparisonDocument();
        doc.setId(c.id());
        doc.setExperimentId(c.experimentId());
        doc.setEngineType(c.engineType());
        doc.setEngineKey(c.engineKey());
        doc.setDecisionId(c.decisionId());
        doc.setChampionVersion(c.championVersion());
        doc.setChallengerVersion(c.challengerVersion());
        doc.setDivergent(c.divergent());
        doc.setChampionSummary(c.championSummary());
        doc.setChallengerSummary(c.challengerSummary());
        doc.setDiffFields(c.diffFields());
        doc.setChampionTimeMs(c.championTimeMs());
        doc.setChallengerTimeMs(c.challengerTimeMs());
        doc.setOccurredAt(c.occurredAt());
        try {
            mongoTemplate.insert(doc, SHADOW_COLLECTION);
            return true;
        } catch (DuplicateKeyException ignored) {
            return false;
        }
    }

    @Override
    public List<ShadowComparison> findComparisons(String experimentId, Boolean onlyDivergent, int page, int size) {
        Query q = buildComparisonQuery(experimentId, onlyDivergent)
            .with(Sort.by(Sort.Direction.DESC, "occurredAt"))
            .skip((long) page * size)
            .limit(size);
        return mongoTemplate.find(q, ShadowComparisonDocument.class, SHADOW_COLLECTION).stream()
            .map(d -> new ShadowComparison(
                d.getId(), d.getExperimentId(), d.getEngineType(), d.getEngineKey(), d.getDecisionId(),
                d.getChampionVersion(), d.getChallengerVersion(), d.isDivergent(),
                d.getChampionSummary(), d.getChallengerSummary(), d.getDiffFields(),
                d.getChampionTimeMs(), d.getChallengerTimeMs(), d.getOccurredAt()
            )).toList();
    }

    @Override
    public long countComparisons(String experimentId, Boolean onlyDivergent) {
        return mongoTemplate.count(buildComparisonQuery(experimentId, onlyDivergent), ShadowComparisonDocument.class, SHADOW_COLLECTION);
    }

    @Override
    public long countDivergences(String experimentId) {
        return countComparisons(experimentId, Boolean.TRUE);
    }

    private static Query buildComparisonQuery(String experimentId, Boolean onlyDivergent) {
        Query q = new Query().addCriteria(Criteria.where("experimentId").is(experimentId));
        if (Boolean.TRUE.equals(onlyDivergent)) {
            q.addCriteria(Criteria.where("divergent").is(true));
        }
        return q;
    }

    private static ExperimentDocument toDocument(Experiment e) {
        ExperimentDocument doc = new ExperimentDocument();
        doc.setId(e.id());
        doc.setEngineType(e.engineType());
        doc.setEngineKey(e.engineKey());
        doc.setMode(e.mode().name());
        doc.setStatus(e.status().name());
        doc.setChampionVersion(e.championVersion());
        doc.setChallengerVersion(e.challengerVersion());
        doc.setChallengerPercentage(e.challengerPercentage());
        doc.setRoutingKeyField(e.routingKeyField());
        doc.setPolicyVersion(e.policyVersion());
        doc.setDispatch(new DispatchSubdocument(e.dispatch()));
        doc.setCreatedBy(e.createdBy());
        doc.setApprovedBy(e.approvedBy());
        doc.setPromotedFromReason(e.promotedFromReason());
        doc.setPromotedVersionNumber(e.promotedVersionNumber());
        doc.setCreatedAt(e.createdAt());
        doc.setEndedAt(e.endedAt());
        doc.setVersion(e.version());
        return doc;
    }

    private static Experiment toDomain(ExperimentDocument d) {
        DispatchSubdocument ds = d.getDispatch();
        ExperimentDispatch dispatch = ds == null
            ? ExperimentDispatch.pending(d.getId())
            : new ExperimentDispatch(ds.getEventId(), ds.getStatus(), ds.getAttempts(), ds.getLastAttemptAt(), ds.getPublishedAt(), ds.getLastError());
        return new Experiment(
            d.getId(), d.getEngineType(), d.getEngineKey(),
            ExperimentMode.valueOf(d.getMode()), ExperimentStatus.valueOf(d.getStatus()),
            d.getChampionVersion(), d.getChallengerVersion(), d.getChallengerPercentage(),
            d.getRoutingKeyField(), d.getPolicyVersion(), dispatch,
            d.getCreatedBy(), d.getApprovedBy(), d.getPromotedFromReason(), d.getPromotedVersionNumber(),
            d.getCreatedAt(), d.getEndedAt(), d.getVersion()
        );
    }
}
