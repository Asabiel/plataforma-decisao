package com.plataformadecisao.controlplane.topology.adapter.out.persistence;

import com.plataformadecisao.controlplane.topology.domain.model.RuntimeInstanceRecord;
import com.plataformadecisao.controlplane.topology.domain.model.TopologyEngineType;
import com.plataformadecisao.controlplane.topology.domain.port.out.RuntimeInstanceRepositoryPort;
import com.plataformadecisao.core.engine.EngineKey;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Component;

/**
 * Adaptador MongoDB que persiste heartbeats com upsert atômico condicional monotônico
 * ({@code lastHeartbeatAt <= incoming}) e chave composta {@code (engineType, engineKey, instanceId)} (RN-016).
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
            .set("engineType", record.engineType().name())
            .set("engineKey", record.engineKey().value())
            .set("instanceId", record.instanceId())
            .set("activeVersion", record.activeVersion())
            .set("startedAt", startedAt)
            .set("lastHeartbeatAt", heartbeatAt)
            .set("hostAddress", record.hostAddress())
            .set("executionsLastMinute", record.executionsLastMinute())
            .set("nodeName", record.nodeName())
            .set("podNamespace", record.podNamespace())
            .set("updatedAt", Instant.now().truncatedTo(ChronoUnit.MILLIS));

        try {
            mongoTemplate.upsert(query, update, RuntimeInstanceDocument.class);
            return true;
        } catch (DuplicateKeyException ex) {
            return false;
        }
    }

    @Override
    public boolean deleteIfNotNewer(String id, Instant shutdownTimestamp) {
        Instant cutoff = shutdownTimestamp.truncatedTo(ChronoUnit.MILLIS);
        Query query = Query.query(
            Criteria.where("_id").is(id)
                .and("lastHeartbeatAt").lte(cutoff)
        );
        return mongoTemplate.remove(query, RuntimeInstanceDocument.class).getDeletedCount() > 0;
    }

    @Override
    public List<RuntimeInstanceRecord> findAll() {
        return repository.findAll().stream()
            .map(MongoRuntimeInstanceRepositoryAdapter::toDomain)
            .toList();
    }

    @Override
    public List<RuntimeInstanceRecord> findByEngineTypeAndKey(TopologyEngineType engineType, EngineKey engineKey) {
        Criteria typeCriteria = engineType == TopologyEngineType.NATIVE
            ? new Criteria().orOperator(
                Criteria.where("engineType").is(TopologyEngineType.NATIVE.name()),
                Criteria.where("engineType").exists(false),
                Criteria.where("engineType").is(null)
            )
            : Criteria.where("engineType").is(engineType.name());

        Query query = Query.query(
            new Criteria().andOperator(
                Criteria.where("engineKey").is(engineKey.value()),
                typeCriteria
            )
        ).with(Sort.by(Sort.Direction.ASC, "instanceId"));

        return mongoTemplate.find(query, RuntimeInstanceDocument.class).stream()
            .map(MongoRuntimeInstanceRepositoryAdapter::toDomain)
            .toList();
    }

    private static RuntimeInstanceRecord toDomain(RuntimeInstanceDocument doc) {
        return new RuntimeInstanceRecord(
            doc.getId(),
            TopologyEngineType.fromRawOrDefault(doc.getEngineType()),
            new EngineKey(doc.getEngineKey()),
            doc.getInstanceId(),
            doc.getActiveVersion(),
            doc.getStartedAt(),
            doc.getLastHeartbeatAt(),
            doc.getHostAddress(),
            doc.getExecutionsLastMinute() == null ? 0L : Math.max(0L, doc.getExecutionsLastMinute()),
            doc.getNodeName(),
            doc.getPodNamespace()
        );
    }
}
