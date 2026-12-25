package com.plataformadecisao.controlplane.kiedmn.adapter.out.persistence;

import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnSnapshot;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnVersionSummary;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KiePublicationDispatchStatus;
import com.plataformadecisao.controlplane.kiedmn.domain.model.PublishedKieVersionsPage;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnSnapshotRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KiePublicationOutboxPort;
import com.plataformadecisao.controlplane.tenant.application.service.TenantContextHolder;
import com.plataformadecisao.core.engine.EngineKey;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Component;

/**
 * Adaptador MongoDB append-only para {@code kie_snapshots} e controle de Embedded Outbox DMN.
 */
@Component
public class MongoKieDmnSnapshotRepositoryAdapter implements KieDmnSnapshotRepositoryPort, KiePublicationOutboxPort {

    private static final Duration CLAIM_LEASE_DURATION = Duration.ofSeconds(30);

    private final SpringDataKieDmnSnapshotRepository repository;
    private final MongoTemplate mongoTemplate;
    private final KieDmnSnapshotPersistenceMapper mapper;
    private final String claimOwner;

    public MongoKieDmnSnapshotRepositoryAdapter(
        SpringDataKieDmnSnapshotRepository repository,
        MongoTemplate mongoTemplate,
        KieDmnSnapshotPersistenceMapper mapper
    ) {
        this.repository = repository;
        this.mongoTemplate = mongoTemplate;
        this.mapper = mapper;
        this.claimOwner = resolveClaimOwner();
    }

    private static String resolveClaimOwner() {
        String envHost = System.getenv("HOSTNAME");
        if (envHost != null && !envHost.isBlank()) {
            return envHost;
        }
        return "control-plane-" + UUID.randomUUID();
    }

    @Override
    public KieDmnSnapshot save(KieDmnSnapshot snapshot) {
        try {
            KieDmnSnapshotDocument doc = mapper.toDocument(snapshot);
            doc.setTenantId(TenantContextHolder.currentId());
            KieDmnSnapshotDocument inserted = mongoTemplate.insert(doc);
            return mapper.toDomain(inserted);
        } catch (DuplicateKeyException ex) {
            throw new IllegalStateException(
                "Snapshot DMN duplicado para o motor '%s' na versão %d."
                    .formatted(snapshot.engineKey().value(), snapshot.versionNumber()),
                ex
            );
        }
    }

    @Override
    public Optional<KieDmnSnapshot> findById(String id) {
        return repository.findById(id).map(mapper::toDomain);
    }

    @Override
    public Optional<KieDmnSnapshot> findLatestByEngineKey(EngineKey engineKey) {
        return repository.findTopByTenantIdAndEngineKeyOrderByVersionNumberDesc(TenantContextHolder.currentId(), engineKey.value())
            .map(mapper::toDomain);
    }

    @Override
    public Optional<KieDmnSnapshot> findByEngineKeyAndVersion(EngineKey engineKey, int versionNumber) {
        return repository.findByTenantIdAndEngineKeyAndVersionNumber(TenantContextHolder.currentId(), engineKey.value(), versionNumber)
            .map(mapper::toDomain);
    }

    @Override
    public PublishedKieVersionsPage findPageByEngineKeyOrderByVersionDesc(EngineKey engineKey, int page, int size) {
        PageRequest pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "versionNumber"));
        Page<KieDmnSnapshotDocument> result = repository.findSummariesByTenantIdAndEngineKeyOrderByVersionNumberDesc(
            TenantContextHolder.currentId(),
            engineKey.value(),
            pageable
        );
        List<KieDmnVersionSummary> items = result.getContent().stream()
            .map(mapper::toSummary)
            .toList();
        return new PublishedKieVersionsPage(
            items,
            result.getNumber(),
            result.getSize(),
            result.getTotalElements(),
            result.getTotalPages()
        );
    }

    @Override
    public List<KieDmnSnapshot> findPendingForRelay(Instant retryBefore, int limit) {
        Instant now = Instant.now();
        Instant claimUntil = now.plus(CLAIM_LEASE_DURATION);
        Criteria criteria = new Criteria().andOperator(
            Criteria.where("publicationDispatch.status").is(KiePublicationDispatchStatus.PENDING.name()),
            new Criteria().orOperator(
                Criteria.where("publicationDispatch.lastAttemptAt").isNull(),
                Criteria.where("publicationDispatch.lastAttemptAt").lte(retryBefore)
            ),
            new Criteria().orOperator(
                Criteria.where("publicationDispatch.claimUntil").isNull(),
                Criteria.where("publicationDispatch.claimUntil").lte(now)
            )
        );
        Query query = Query.query(criteria)
            .with(Sort.by(Sort.Direction.ASC, "publishedAt"));
        Update claimUpdate = new Update()
            .set("publicationDispatch.claimUntil", claimUntil)
            .set("publicationDispatch.claimOwner", claimOwner);
        FindAndModifyOptions options = FindAndModifyOptions.options().returnNew(true);

        List<KieDmnSnapshot> claimed = new ArrayList<>();
        for (int i = 0; i < limit; i++) {
            KieDmnSnapshotDocument doc = mongoTemplate.findAndModify(
                query,
                claimUpdate,
                options,
                KieDmnSnapshotDocument.class
            );
            if (doc == null) {
                break;
            }
            claimed.add(mapper.toDomain(doc));
        }
        return claimed;
    }

    @Override
    public long countPending() {
        Query query = Query.query(
            Criteria.where("publicationDispatch.status").is(KiePublicationDispatchStatus.PENDING.name())
        );
        return mongoTemplate.count(query, KieDmnSnapshotDocument.class);
    }

    @Override
    public void markDispatchSent(String snapshotId, int nextAttempts, Instant attemptAt) {
        Update update = new Update()
            .set("publicationDispatch.status", KiePublicationDispatchStatus.SENT.name())
            .set("publicationDispatch.attempts", nextAttempts)
            .set("publicationDispatch.lastAttemptAt", attemptAt)
            .set("publicationDispatch.publishedToKafkaAt", attemptAt)
            .unset("publicationDispatch.lastError")
            .unset("publicationDispatch.claimUntil")
            .unset("publicationDispatch.claimOwner");
        mongoTemplate.updateFirst(
            Query.query(Criteria.where("_id").is(snapshotId)),
            update,
            KieDmnSnapshotDocument.class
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
        KiePublicationDispatchStatus nextStatus = nextAttempts >= maxAttempts
            ? KiePublicationDispatchStatus.FAILED
            : KiePublicationDispatchStatus.PENDING;
        Update update = new Update()
            .set("publicationDispatch.status", nextStatus.name())
            .set("publicationDispatch.attempts", nextAttempts)
            .set("publicationDispatch.lastAttemptAt", attemptAt)
            .set("publicationDispatch.lastError", error)
            .unset("publicationDispatch.claimUntil")
            .unset("publicationDispatch.claimOwner");
        mongoTemplate.updateFirst(
            Query.query(Criteria.where("_id").is(snapshotId)),
            update,
            KieDmnSnapshotDocument.class
        );
    }
}
