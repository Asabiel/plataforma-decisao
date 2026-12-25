package com.plataformadecisao.runtime.evaluation.config;

import com.plataformadecisao.core.evaluation.DecisionTableEvaluator;
import com.plataformadecisao.core.evaluation.RuleEvaluator;
import com.plataformadecisao.runtime.evaluation.application.service.RuntimeEvaluationService;
import com.plataformadecisao.runtime.evaluation.application.service.SnapshotLifecycleService;
import com.plataformadecisao.runtime.evaluation.domain.model.ActiveRuleSnapshot;
import com.plataformadecisao.runtime.evaluation.domain.model.RuntimeIdentity;
import com.plataformadecisao.runtime.evaluation.domain.port.out.ActiveSnapshotStorePort;
import com.plataformadecisao.runtime.evaluation.domain.port.out.AuditEventDispatcherPort;
import com.plataformadecisao.runtime.evaluation.domain.port.out.ExecutionRateTrackerPort;
import com.plataformadecisao.runtime.evaluation.domain.port.out.ExperimentSlotStorePort;
import com.plataformadecisao.runtime.evaluation.domain.port.out.RuntimeMetricsPort;
import com.plataformadecisao.runtime.evaluation.domain.port.out.ShadowEvaluationDispatcherPort;
import com.plataformadecisao.runtime.evaluation.domain.port.out.SnapshotActivatedHookPort;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Clock;
import java.time.Instant;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Composição dos beans do contexto hexagonal {@code evaluation} e registro de métricas Micrometer.
 */
@Configuration
public class RuntimeBeanConfig {

    @Bean
    Clock systemClock() {
        return Clock.systemUTC();
    }

    @Bean
    RuntimeIdentity runtimeIdentity(
        @Value("${app.runtime.engine-key:}") String rawEngineKey,
        @Value("${app.runtime.instance-id:}") String rawInstanceId,
        Clock systemClock
    ) {
        return RuntimeIdentity.create(rawEngineKey, rawInstanceId, Instant.now(systemClock));
    }

    @Bean
    RuleEvaluator decisionTableEvaluator() {
        return new DecisionTableEvaluator();
    }

    @Bean
    @ConditionalOnMissingBean(SnapshotActivatedHookPort.class)
    SnapshotActivatedHookPort defaultSnapshotActivatedHookPort() {
        return SnapshotActivatedHookPort.NOOP;
    }

    @Bean
    RuntimeMetricsPort runtimeMetricsPort(
        ObjectProvider<MeterRegistry> meterRegistryProvider,
        RuntimeIdentity identity,
        ActiveSnapshotStorePort snapshotStore
    ) {
        MeterRegistry registry = meterRegistryProvider.getIfAvailable();
        if (registry == null) {
            return RuntimeMetricsPort.NOOP;
        }

        Gauge.builder(
                "plataforma_decisao_active_rule_version",
                snapshotStore,
                store -> store.current().map(ActiveRuleSnapshot::versionNumber).orElse(0)
            )
            .description("Versão publicada atualmente carregada em memória no engine-runtime (0 quando ausente)")
            .tag("engineKey", identity.configuredEngineKey().value())
            .tag("instanceId", identity.instanceId())
            .register(registry);

        return new RuntimeMetricsPort() {
            @Override
            public void recordEvaluation(String engineKey, boolean matched, boolean fallbackApplied, long durationMicros) {
                Counter.builder("plataforma_decisao_evaluations_total")
                    .tag("engineKey", engineKey)
                    .tag("matched", String.valueOf(matched))
                    .tag("fallbackApplied", String.valueOf(fallbackApplied))
                    .register(registry)
                    .increment();

                Timer.builder("plataforma_decisao_evaluation_duration_seconds")
                    .tag("engineKey", engineKey)
                    .register(registry)
                    .record(durationMicros, TimeUnit.MICROSECONDS);
            }

            @Override
            public void onActiveVersionChanged(String engineKey, String instanceId, int versionNumber) {
                // O gauge reativo já consulta o valor atômico corrente via ActiveSnapshotStorePort.current().
            }
        };
    }

    @Bean
    RuntimeEvaluationService runtimeEvaluationService(
        RuntimeIdentity identity,
        ActiveSnapshotStorePort snapshotStore,
        RuleEvaluator ruleEvaluator,
        RuntimeMetricsPort metricsPort,
        ExecutionRateTrackerPort executionRateTracker,
        ObjectProvider<ExperimentSlotStorePort> experimentSlotStoreProvider,
        ObjectProvider<ShadowEvaluationDispatcherPort> shadowDispatcherProvider,
        ObjectProvider<AuditEventDispatcherPort> auditDispatcherProvider,
        @Value("${app.audit.masking-salt:local-dev-salt}") String maskingSalt,
        @Value("${app.audit.include-trace:true}") boolean includeTrace,
        @Value("${app.runtime.node-name:}") String nodeName,
        @Value("${app.runtime.pod-namespace:}") String podNamespace
    ) {
        RuntimeEvaluationService service = new RuntimeEvaluationService(
            identity,
            snapshotStore,
            ruleEvaluator,
            metricsPort,
            executionRateTracker,
            nodeName,
            podNamespace
        );
        service.configureOnda2(
            experimentSlotStoreProvider.getIfAvailable(),
            shadowDispatcherProvider.getIfAvailable(),
            auditDispatcherProvider.getIfAvailable(),
            maskingSalt,
            includeTrace
        );
        return service;
    }

    @Bean
    SnapshotLifecycleService snapshotLifecycleService(
        RuntimeIdentity identity,
        ActiveSnapshotStorePort snapshotStore,
        SnapshotActivatedHookPort activatedHook,
        RuntimeMetricsPort metricsPort,
        Clock systemClock
    ) {
        return new SnapshotLifecycleService(identity, snapshotStore, activatedHook, metricsPort, systemClock);
    }
}
