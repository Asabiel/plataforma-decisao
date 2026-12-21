package com.plataformadecisao.controlplane.topology.adapter.out.persistence;

import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.IndexInfo;
import org.springframework.data.mongodb.core.index.IndexOperations;
import org.springframework.stereotype.Component;

/**
 * Remove índices legados da {@code US-006} em {@code runtime_instances} (caso existam)
 * e garante os novos índices compostos por {@code (engineType, engineKey, ...)} (RN-016).
 */
@Component
public class TopologyIndexMigrationConfig implements SmartInitializingSingleton {

    private static final Logger log = LoggerFactory.getLogger(TopologyIndexMigrationConfig.class);

    static final Set<String> LEGACY_INDEX_NAMES = Set.of(
        "idx_runtime_instances_engine_instance_unique",
        "idx_runtime_instances_engine_heartbeat_desc"
    );

    private final MongoTemplate mongoTemplate;

    public TopologyIndexMigrationConfig(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public void afterSingletonsInstantiated() {
        migrateIndexes();
    }

    void migrateIndexes() {
        try {
            IndexOperations indexOps = mongoTemplate.indexOps(RuntimeInstanceDocument.class);
            List<IndexInfo> existingIndexes = indexOps.getIndexInfo();
            for (IndexInfo indexInfo : existingIndexes) {
                if (LEGACY_INDEX_NAMES.contains(indexInfo.getName())) {
                    indexOps.dropIndex(indexInfo.getName());
                    log.info("Índice legado removido de runtime_instances: {}", indexInfo.getName());
                }
            }
            indexOps.ensureIndex(new Index()
                .named("idx_runtime_instances_type_engine_instance_unique")
                .on("engineType", Sort.Direction.ASC)
                .on("engineKey", Sort.Direction.ASC)
                .on("instanceId", Sort.Direction.ASC)
                .unique());
            indexOps.ensureIndex(new Index()
                .named("idx_runtime_instances_type_engine_heartbeat_desc")
                .on("engineType", Sort.Direction.ASC)
                .on("engineKey", Sort.Direction.ASC)
                .on("lastHeartbeatAt", Sort.Direction.DESC));
        } catch (RuntimeException ex) {
            log.warn("Falha ao verificar/migrar índices de runtime_instances no startup: {}", ex.getMessage());
        }
    }
}
