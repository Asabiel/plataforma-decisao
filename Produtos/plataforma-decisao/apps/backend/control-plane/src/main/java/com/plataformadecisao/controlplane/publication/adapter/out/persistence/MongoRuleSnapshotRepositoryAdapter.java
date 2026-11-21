package com.plataformadecisao.controlplane.publication.adapter.out.persistence;

import com.plataformadecisao.controlplane.publication.domain.model.PublicationDispatchStatus;
import com.plataformadecisao.controlplane.publication.domain.model.PublishedVersionsPage;
import com.plataformadecisao.controlplane.publication.domain.model.RuleSnapshot;
import com.plataformadecisao.controlplane.publication.domain.model.RuleVersionSummary;
import com.plataformadecisao.controlplane.publication.domain.port.out.PublicationOutboxPort;
import com.plataformadecisao.controlplane.publication.domain.port.out.RuleSnapshotRepositoryPort;
import com.plataformadecisao.core.engine.EngineKey;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Component;

/**
 * Adaptador MongoDB append-only para {@code rule_snapshots} e controle de Embedded Outbox.
 */
@Component
public class MongoRuleSnapshotRepositoryAdapter implements RuleSnapshotRepositoryPort, PublicationOutboxPort {

    private final SpringDataRuleSnapshotRepository repository;
    private final MongoTemplate mongoTemplate;
    private final RuleSnapshotPersistenceMapper mapper;

    public MongoRuleSnapshotRepositoryAdapter(
        SpringDataRuleSnapshotRepository repository,
        MongoTemplate mongoTemplate,
        RuleSnapshotPersistenceMapper mapper
    ) {
        this.repository = repository;
        this.mongoTemplate = mongoTemplate;
        this.mapper = mapper;
    }

    @Override
    public RuleSnapshot save(RuleSnapshot snapshot) {
        try {
            RuleSnapshotDocument inserted = mongoTemplate.insert(mapper.toDocument(snapshot));
            return mapper.toDomain(inserted);
        } catch (DuplicateKeyException ex) {
            throw new IllegalStateException(
                "Snapshot duplicado para o motor '%s' na versão %d."
                    .formatted(snapshot.engineKey().value(), snapshot.versionNumber()),
                ex
            );
        }
    }

    @Override
    public Optional<RuleSnapshot> findById(String id) {
        return repository.findById(id).map(mapper::toDomain);
    }

    @Override
    public Optional<RuleSnapshot> findLatestByEngineKey(EngineKey engineKey) {
        return repository.findTopByEngineKeyOrderByVersionNumberDesc(engineKey.value())
            .map(mapper::toDomain);
    }

    @Override
    public Optional<RuleSnapshot> findByEngineKeyAndVersion(EngineKey engineKey, int versionNumber) {
        return repository.findByEngineKeyAndVersionNumber(engineKey.value(), versionNumber)
            .map(mapper::toDomain);
    }

    @Override
    public PublishedVersionsPage findPageByEngineKeyOrderByVersionDesc(EngineKey engineKey, int page, int size) {
        Page<RuleSnapshotDocument> result = repository.findByEngineKeyOrderByVersionNumberDesc(
            engineKey.value(),
            PageRequest.of(page, size)
        );
        List<RuleVersionSummary> items = result.getContent().stream()
            .map(mapper::toDomain)
            .map(RuleSnapshot::toSummary)
            .toList();
        return new PublishedVersionsPage(
            items,
            result.getNumber(),
            result.getSize(),
            result.getTotalElements(),
            result.getTotalPages()
        );
    }

    @Override
    public List<RuleSnapshot> findPendingForRelay(Instant retryBefore, int limit) {
        Criteria criteria = new Criteria().andOperator(
            Criteria.where("publicationDispatch.status").is(PublicationDispatchStatus.PENDING.name()),
            new Criteria().orOperator(
                Criteria.where("publicationDispatch.lastAttemptAt").isNull(),
                Criteria.where("publicationDispatch.lastAttemptAt").lte(retryBefore)
            )
        );
        Query query = Query.query(criteria)
            .with(Sort.by(Sort.Direction.ASC, "publishedAt"))
            .limit(limit);
        return mongoTemplate.find(query, RuleSnapshotDocument.class).stream()
            .map(mapper::toDomain)
            .toList();
    }

    @Override
    public long countPending() {
        Query query = Query.query(
            Criteria.where("publicationDispatch.status").is(PublicationDispatchStatus.PENDING.name())
        );
        return mongoTemplate.count(query, RuleSnapshotDocument.class);
    }

    @Override
    public void markDispatchSent(String snapshotId, int nextAttempts, Instant attemptAt) {
        Update update = new Update()
            .set("publicationDispatch.status", PublicationDispatchStatus.SENT.name())
            .set("publicationDispatch.attempts", nextAttempts)
            .set("publicationDispatch.lastAttemptAt", attemptAt)
            .set("publicationDispatch.publishedToKafkaAt", attemptAt)
            .unset("publicationDispatch.lastError");
        mongoTemplate.updateFirst(
            Query.query(Criteria.where("_id").is(snapshotId)),
            update,
            RuleSnapshotDocument.class
        );
    }

    @Override
    public void markDispatchFailedAttempt(
        String snapshotId,
        int nextAttempts,
        Instant attemptAt,
        String error,
        int maxAttempts
    ) {
        PublicationDispatchStatus nextStatus = nextAttempts >= maxAttempts
            ? PublicationDispatchStatus.FAILED
            : PublicationDispatchStatus.PENDING;
        Update update = new Update()
            .set("publicationDispatch.status", nextStatus.name())
            .set("publicationDispatch.attempts", nextAttempts)
            .set("publicationDispatch.lastAttemptAt", attemptAt)
            .set("publicationDispatch.lastError", error);
        mongoTemplate.updateFirst(
            Query.query(Criteria.where("_id").is(snapshotId)),
            update,
            RuleSnapshotDocument.class
        );
    }
}
