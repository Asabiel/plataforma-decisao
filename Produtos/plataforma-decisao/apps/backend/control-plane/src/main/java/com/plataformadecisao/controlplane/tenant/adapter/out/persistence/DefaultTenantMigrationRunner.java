package com.plataformadecisao.controlplane.tenant.adapter.out.persistence;

import com.plataformadecisao.controlplane.tenant.domain.model.Tenant;
import com.plataformadecisao.controlplane.tenant.domain.port.out.TenantRepositoryPort;
import com.plataformadecisao.core.tenant.TenantId;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.IndexInfo;
import org.springframework.data.mongodb.core.index.IndexOperations;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Component;

/**
 * Migração idempotente retrocompatível garantindo tenant {@code "default"}, backfill em coleções legadas
 * e substituição de índices únicos single-field por índices compostos {@code (tenantId, key)} (US-030, RN-031).
 */
@Component
public class DefaultTenantMigrationRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DefaultTenantMigrationRunner.class);

    private static final List<String> BACKFILL_COLLECTIONS = List.of(
        "engines",
        "rule_drafts",
        "rule_snapshots",
        "kie_engines",
        "kie_drafts",
        "kie_snapshots",
        "data_connectors",
        "test_scenarios"
    );

    private final TenantRepositoryPort tenantRepository;
    private final MongoTemplate mongoTemplate;
    private final Clock clock;

    public DefaultTenantMigrationRunner(TenantRepositoryPort tenantRepository, MongoTemplate mongoTemplate, Clock clock) {
        this.tenantRepository = tenantRepository;
        this.mongoTemplate = mongoTemplate;
        this.clock = clock;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            ensureDefaultTenant();
            backfillLegacyDocuments();
            migrateLegacyUniqueIndex("engines", "idx_engines_engine_key_unique", "idx_engines_tenant_engine_key_unique", "engineKey");
            migrateLegacyUniqueIndex("kie_engines", "idx_kie_engines_engine_key_unique", "idx_kie_engines_tenant_engine_key_unique", "engineKey");
            migrateLegacyUniqueIndex("rule_drafts", "idx_rule_drafts_engine_key_unique", "idx_rule_drafts_tenant_engine_key_unique", "engineKey");
            migrateLegacyUniqueIndex("kie_drafts", "idx_kie_drafts_engine_key_unique", "idx_kie_drafts_tenant_engine_key_unique", "engineKey");
            migrateLegacyUniqueIndex("data_connectors", "idx_data_connectors_key_unique", "idx_data_connectors_tenant_key_unique", "connectorKey");
            migrateLegacyCompoundUniqueIndex("rule_snapshots", "idx_rule_snapshots_engine_version_unique", "idx_rule_snapshots_tenant_engine_version_unique");
            migrateLegacyCompoundUniqueIndex("kie_snapshots", "idx_kie_snapshots_engine_version_unique", "idx_kie_snapshots_tenant_engine_version_unique");
            migrateLegacyTestScenarioIndexes();
        } catch (Exception ex) {
            log.warn("Migração multi-tenant inicial ignorada/parcial: {}", ex.getMessage());
        }
    }

    private void ensureDefaultTenant() {
        if (!tenantRepository.existsByTenantId(TenantId.DEFAULT.value())) {
            Instant now = clock.instant();
            tenantRepository.save(new Tenant(
                null,
                TenantId.DEFAULT,
                "Default",
                "Tenant padrão retrocompatível para dados legados.",
                true,
                null,
                now,
                now
            ));
        }
    }

    private void backfillLegacyDocuments() {
        Query missingTenant = Query.query(new Criteria().orOperator(
            Criteria.where("tenantId").exists(false),
            Criteria.where("tenantId").is(null)
        ));
        Update setDefault = new Update().set("tenantId", TenantId.DEFAULT.value());
        for (String collection : BACKFILL_COLLECTIONS) {
            if (mongoTemplate.collectionExists(collection)) {
                mongoTemplate.updateMulti(missingTenant, setDefault, collection);
            }
        }
    }

    private void migrateLegacyUniqueIndex(String collection, String legacyIndexName, String newIndexName, String keyField) {
        if (!mongoTemplate.collectionExists(collection)) {
            return;
        }
        IndexOperations ops = mongoTemplate.indexOps(collection);
        for (IndexInfo info : ops.getIndexInfo()) {
            if (legacyIndexName.equals(info.getName())
                || (info.isUnique() && info.getIndexFields().size() == 1
                && keyField.equals(info.getIndexFields().getFirst().getKey()))) {
                log.info("Removendo índice único legado '{}' em '{}' para habilitar multi-tenancy.", info.getName(), collection);
                ops.dropIndex(info.getName());
            }
        }
        ops.createIndex(new Index()
            .on("tenantId", Sort.Direction.ASC)
            .on(keyField, Sort.Direction.ASC)
            .named(newIndexName)
            .unique());
    }

    private void migrateLegacyCompoundUniqueIndex(String collection, String legacyIndexName, String newIndexName) {
        if (!mongoTemplate.collectionExists(collection)) {
            return;
        }
        IndexOperations ops = mongoTemplate.indexOps(collection);
        for (IndexInfo info : ops.getIndexInfo()) {
            if (legacyIndexName.equals(info.getName())
                || ("idx_rule_snapshots_engine_version_desc".equals(info.getName()) && "rule_snapshots".equals(collection))
                || ("idx_kie_snapshots_engine_version_desc".equals(info.getName()) && "kie_snapshots".equals(collection))) {
                log.info("Removendo índice composto legado '{}' em '{}' para habilitar multi-tenancy.", info.getName(), collection);
                ops.dropIndex(info.getName());
            }
        }
        ops.createIndex(new Index()
            .on("tenantId", Sort.Direction.ASC)
            .on("engineKey", Sort.Direction.ASC)
            .on("versionNumber", Sort.Direction.ASC)
            .named(newIndexName)
            .unique());
    }

    private void migrateLegacyTestScenarioIndexes() {
        String collection = "test_scenarios";
        if (!mongoTemplate.collectionExists(collection)) {
            return;
        }
        IndexOperations ops = mongoTemplate.indexOps(collection);
        for (IndexInfo info : ops.getIndexInfo()) {
            if ("idx_test_scenarios_unique_name".equals(info.getName())
                || "idx_test_scenarios_engine_enabled".equals(info.getName())) {
                log.info("Removendo índice legado '{}' em '{}' para habilitar multi-tenancy.", info.getName(), collection);
                ops.dropIndex(info.getName());
            }
        }
        ops.createIndex(new Index()
            .on("tenantId", Sort.Direction.ASC)
            .on("engineType", Sort.Direction.ASC)
            .on("engineKey", Sort.Direction.ASC)
            .on("name", Sort.Direction.ASC)
            .named("idx_test_scenarios_tenant_unique_name")
            .unique());
        ops.createIndex(new Index()
            .on("tenantId", Sort.Direction.ASC)
            .on("engineType", Sort.Direction.ASC)
            .on("engineKey", Sort.Direction.ASC)
            .on("enabled", Sort.Direction.ASC)
            .named("idx_test_scenarios_tenant_engine_enabled"));
    }
}
