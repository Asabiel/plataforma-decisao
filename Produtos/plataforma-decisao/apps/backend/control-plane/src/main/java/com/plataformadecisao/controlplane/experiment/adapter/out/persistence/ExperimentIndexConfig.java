package com.plataformadecisao.controlplane.experiment.adapter.out.persistence;

import jakarta.annotation.PostConstruct;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.IndexOperations;
import org.springframework.data.mongodb.core.index.PartialIndexFilter;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.stereotype.Component;

/**
 * Cria o índice único parcial {@code status == "ACTIVE"} em {@code experiment_policies}
 * e o índice TTL em {@code shadow_comparisons} (US-022, RN-023).
 */
@Component
public class ExperimentIndexConfig {

    private final MongoTemplate mongoTemplate;
    private final long shadowTtlSeconds;

    public ExperimentIndexConfig(
        MongoTemplate mongoTemplate,
        @Value("${app.experiment.shadow-ttl-seconds:2592000}") long shadowTtlSeconds
    ) {
        this.mongoTemplate = mongoTemplate;
        this.shadowTtlSeconds = Math.max(60L, shadowTtlSeconds);
    }

    @PostConstruct
    void ensureIndexes() {
        IndexOperations expOps = mongoTemplate.indexOps("experiment_policies");
        expOps.createIndex(new Index()
            .on("engineType", Sort.Direction.ASC)
            .on("engineKey", Sort.Direction.ASC)
            .unique()
            .partial(PartialIndexFilter.of(Criteria.where("status").is("ACTIVE")))
            .named("idx_experiment_active_unique"));
        expOps.createIndex(new Index()
            .on("dispatch.status", Sort.Direction.ASC)
            .on("dispatch.claimUntil", Sort.Direction.ASC)
            .named("idx_experiment_dispatch_claim"));

        IndexOperations shadowOps = mongoTemplate.indexOps("shadow_comparisons");
        shadowOps.createIndex(new Index()
            .on("experimentId", Sort.Direction.ASC)
            .on("divergent", Sort.Direction.ASC)
            .on("occurredAt", Sort.Direction.DESC)
            .named("idx_shadow_exp_divergent"));
        shadowOps.createIndex(new Index()
            .on("occurredAt", Sort.Direction.ASC)
            .expire(Duration.ofSeconds(shadowTtlSeconds))
            .named("idx_shadow_occurred_at_ttl"));
    }
}
