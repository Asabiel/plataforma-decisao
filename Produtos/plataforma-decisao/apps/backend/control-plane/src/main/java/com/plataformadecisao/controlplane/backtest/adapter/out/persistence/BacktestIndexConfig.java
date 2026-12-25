package com.plataformadecisao.controlplane.backtest.adapter.out.persistence;

import jakarta.annotation.PostConstruct;
import java.time.Duration;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.IndexOperations;
import org.springframework.stereotype.Component;

@Component
public class BacktestIndexConfig {

    private final MongoTemplate mongoTemplate;

    public BacktestIndexConfig(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @PostConstruct
    void ensureIndexes() {
        IndexOperations jobs = mongoTemplate.indexOps("backtest_jobs");
        jobs.createIndex(new Index()
            .on("engineType", Sort.Direction.ASC)
            .on("engineKey", Sort.Direction.ASC)
            .on("createdAt", Sort.Direction.DESC)
            .named("idx_backtest_jobs_engine_created"));
        jobs.createIndex(new Index()
            .on("status", Sort.Direction.ASC)
            .on("claimUntil", Sort.Direction.ASC)
            .named("idx_backtest_jobs_status_claim"));
        jobs.createIndex(new Index()
            .on("expiresAt", Sort.Direction.ASC)
            .expire(Duration.ZERO)
            .named("idx_backtest_jobs_expires_ttl"));

        IndexOperations results = mongoTemplate.indexOps("backtest_results");
        results.createIndex(new Index()
            .on("jobId", Sort.Direction.ASC)
            .on("fromValue", Sort.Direction.ASC)
            .on("toValue", Sort.Direction.ASC)
            .named("idx_backtest_results_job_transition"));
        results.createIndex(new Index()
            .on("expiresAt", Sort.Direction.ASC)
            .expire(Duration.ZERO)
            .named("idx_backtest_results_expires_ttl"));
    }
}
