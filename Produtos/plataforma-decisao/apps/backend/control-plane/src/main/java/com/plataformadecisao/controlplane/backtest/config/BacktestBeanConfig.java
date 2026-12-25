package com.plataformadecisao.controlplane.backtest.config;

import com.plataformadecisao.controlplane.audit.application.service.AuditQueryService;
import com.plataformadecisao.controlplane.backtest.application.service.BacktestJobService;
import com.plataformadecisao.controlplane.backtest.application.service.BacktestWorkerService;
import com.plataformadecisao.controlplane.backtest.domain.port.out.BacktestJsonCodecPort;
import com.plataformadecisao.controlplane.backtest.domain.port.out.BacktestRepositoryPort;
import com.plataformadecisao.controlplane.engine.domain.port.out.EngineRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnDraftRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnEvaluatorPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnSnapshotRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieEngineRepositoryPort;
import com.plataformadecisao.controlplane.publication.domain.port.out.RuleSnapshotRepositoryPort;
import com.plataformadecisao.controlplane.ruleset.domain.port.out.RuleDraftRepositoryPort;
import com.plataformadecisao.core.evaluation.RuleEvaluator;
import java.nio.file.Path;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class BacktestBeanConfig {

    @Bean
    BacktestWorkerService backtestWorkerService(
        BacktestRepositoryPort repository,
        EngineRepositoryPort engineRepository,
        RuleDraftRepositoryPort ruleDraftRepository,
        RuleSnapshotRepositoryPort ruleSnapshotRepository,
        KieEngineRepositoryPort kieEngineRepository,
        KieDmnDraftRepositoryPort kieDraftRepository,
        KieDmnSnapshotRepositoryPort kieSnapshotRepository,
        KieDmnEvaluatorPort kieEvaluator,
        AuditQueryService auditQueryService,
        RuleEvaluator ruleEvaluator,
        BacktestJsonCodecPort jsonCodec,
        Clock clock,
        @Value("${app.backtest.max-concurrent-jobs:2}") int maxConcurrentJobs,
        @Value("${app.audit.masking-salt:local-dev-salt}") String maskingSalt,
        @Value("${HOSTNAME:control-plane}") String claimOwner
    ) {
        return new BacktestWorkerService(
            repository, engineRepository, ruleDraftRepository, ruleSnapshotRepository,
            kieEngineRepository, kieDraftRepository, kieSnapshotRepository, kieEvaluator,
            auditQueryService, ruleEvaluator, jsonCodec, clock, maxConcurrentJobs, maskingSalt, claimOwner
        );
    }

    @Bean
    BacktestJobService backtestJobService(
        BacktestRepositoryPort repository,
        BacktestWorkerService workerService,
        EngineRepositoryPort engineRepository,
        RuleDraftRepositoryPort ruleDraftRepository,
        RuleSnapshotRepositoryPort ruleSnapshotRepository,
        KieEngineRepositoryPort kieEngineRepository,
        KieDmnDraftRepositoryPort kieDraftRepository,
        KieDmnSnapshotRepositoryPort kieSnapshotRepository,
        BacktestJsonCodecPort jsonCodec,
        Clock clock,
        @Value("${app.backtest.max-file-bytes:20971520}") long maxFileBytes,
        @Value("${app.backtest.max-rows:50000}") int maxRows,
        @Value("${app.backtest.ttl-days:30}") long ttlDays,
        @Value("${app.backtest.staging-dir:${java.io.tmpdir}/plataforma-decisao-backtests}") String stagingDir
    ) {
        return new BacktestJobService(
            repository, workerService, engineRepository, ruleDraftRepository, ruleSnapshotRepository,
            kieEngineRepository, kieDraftRepository, kieSnapshotRepository, jsonCodec, clock,
            maxFileBytes, maxRows, ttlDays, Path.of(stagingDir)
        );
    }
}
