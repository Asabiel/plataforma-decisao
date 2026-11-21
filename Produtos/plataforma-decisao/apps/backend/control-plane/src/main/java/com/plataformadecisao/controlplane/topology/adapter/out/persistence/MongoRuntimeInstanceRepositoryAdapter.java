package com.plataformadecisao.controlplane.topology.adapter.out.persistence;

import com.plataformadecisao.controlplane.topology.domain.model.RuntimeInstanceRecord;
import com.plataformadecisao.controlplane.topology.domain.port.out.RuntimeInstanceRepositoryPort;
import com.plataformadecisao.core.engine.EngineKey;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Component;

/**
 * Adaptador MongoDB que persiste heartbeats com upsert atômico condicional monotônico ({@code lastHeartbeatAt <= incoming}).
 */
@Component
public class MongoRuntimeInstanceRepositoryAdapter implements RuntimeInstanceRepositoryPort {

    private final MongoTemplate mongoTemplate;
    private final SpringDataRuntimeInstanceRepository repository;

    public MongoRuntimeInstanceRepositoryAdapter(
        MongoTemplate mongoTemplate,
        SpringDataRuntimeInstanceRepository repository
    ) {
        this.mongoTemplate = mongoTemplate;
        this.repository = repository;
    }

    @Override
    public boolean upsertMonotonic(RuntimeInstanceRecord record) {
        Instant heartbeatAt = record.lastHeartbeatAt().truncatedTo(ChronoUnit.MILLIS);
        Instant startedAt = record.startedAt().truncatedTo(ChronoUnit.MILLIS);

        Query query = Query.query(
            Criteria.where("_id").is(record.id())
                .and("lastHeartbeatAt").lte(heartbeatAt)
        );
        Update update = new Update()
            .setOnInsert("_id", record.id())
            .set("engineKey", record.engineKey().value())
            .set("instanceId", record.instanceId())
            .set("activeVersion", record.activeVersion())
            .set("startedAt", startedAt)
            .set("lastHeartbeatAt", heartbeatAt)
            .set("hostAddress", record.hostAddress())
            .set("updatedAt", Instant.now().truncatedTo(ChronoUnit.MILLIS));

        try {
            mongoTemplate.upsert(query, update, RuntimeInstanceDocument.class);
            return true;
        } catch (DuplicateKeyException ex) {
            return false;
        }
    }

    @Override
    public List<RuntimeInstanceRecord> findAll() {
        return repository.findAll().stream()
            .map(MongoRuntimeInstanceRepositoryAdapter::toDomain)
            .toList();
    }

    @Override
    public List<RuntimeInstanceRecord> findByEngineKey(EngineKey engineKey) {
        return repository.findByEngineKeyOrderByInstanceIdAsc(engineKey.value()).stream()
            .map(MongoRuntimeInstanceRepositoryAdapter::toDomain)
            .toList();
    }

    private static RuntimeInstanceRecord toDomain(RuntimeInstanceDocument doc) {
        return new RuntimeInstanceRecord(
            doc.getId(),
            new EngineKey(doc.getEngineKey()),
            doc.getInstanceId(),
            doc.getActiveVersion(),
            doc.getStartedAt(),
            doc.getLastHeartbeatAt(),
            doc.getHostAddress()
        );
    }
}
