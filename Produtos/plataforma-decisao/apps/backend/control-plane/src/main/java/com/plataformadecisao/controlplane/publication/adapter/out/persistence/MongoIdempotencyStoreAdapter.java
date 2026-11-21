package com.plataformadecisao.controlplane.publication.adapter.out.persistence;

import com.plataformadecisao.controlplane.publication.domain.model.IdempotencyRecord;
import com.plataformadecisao.controlplane.publication.domain.port.out.IdempotencyStorePort;
import java.util.Optional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Component;

/**
 * Armazenamento atômico de {@code Idempotency-Key} em MongoDB com expiração TTL de 24h.
 */
@Component
public class MongoIdempotencyStoreAdapter implements IdempotencyStorePort {

    private final SpringDataIdempotencyKeyRepository repository;
    private final MongoTemplate mongoTemplate;

    public MongoIdempotencyStoreAdapter(
        SpringDataIdempotencyKeyRepository repository,
        MongoTemplate mongoTemplate
    ) {
        this.repository = repository;
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public Optional<IdempotencyRecord> findById(String id) {
        return repository.findById(id)
            .map(doc -> new IdempotencyRecord(
                doc.getId(),
                doc.getRequestHash(),
                doc.getSnapshotId(),
                doc.getVersionNumber(),
                doc.getCreatedAt()
            ));
    }

    @Override
    public boolean saveIfAbsent(IdempotencyRecord record) {
        try {
            mongoTemplate.insert(new IdempotencyKeyDocument(
                record.id(),
                record.requestHash(),
                record.snapshotId(),
                record.versionNumber(),
                record.createdAt()
            ));
            return true;
        } catch (DuplicateKeyException ex) {
            return false;
        }
    }
}
