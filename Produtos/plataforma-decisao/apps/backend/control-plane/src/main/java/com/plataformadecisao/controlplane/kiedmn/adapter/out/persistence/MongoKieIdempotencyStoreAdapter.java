package com.plataformadecisao.controlplane.kiedmn.adapter.out.persistence;

import com.plataformadecisao.controlplane.kiedmn.domain.model.KieIdempotencyRecord;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieIdempotencyStorePort;
import java.util.Optional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Component;

/**
 * Armazenamento atômico TTL 24h de {@code Idempotency-Key} DMN em {@code kie_idempotency_keys}.
 */
@Component
public class MongoKieIdempotencyStoreAdapter implements KieIdempotencyStorePort {

    private final SpringDataKieIdempotencyKeyRepository repository;
    private final MongoTemplate mongoTemplate;

    public MongoKieIdempotencyStoreAdapter(
        SpringDataKieIdempotencyKeyRepository repository,
        MongoTemplate mongoTemplate
    ) {
        this.repository = repository;
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public Optional<KieIdempotencyRecord> findById(String id) {
        return repository.findById(id)
            .map(doc -> new KieIdempotencyRecord(
                doc.getId(),
                doc.getRequestHash(),
                doc.getSnapshotId(),
                doc.getVersionNumber(),
                doc.getCreatedAt()
            ));
    }

    @Override
    public void saveIfAbsent(KieIdempotencyRecord record) {
        try {
            mongoTemplate.insert(new KieIdempotencyKeyDocument(
                record.id(),
                record.requestHash(),
                record.snapshotId(),
                record.versionNumber(),
                record.createdAt()
            ));
        } catch (DuplicateKeyException ignored) {
            // Idempotência concorrente garantida pela chave primária composta <engineKey>:<idempotencyKey>
        }
    }
}
