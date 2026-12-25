package com.plataformadecisao.kieruntime.evaluation.config;

import com.plataformadecisao.kieruntime.evaluation.application.service.KieRuntimeEvaluationService;
import com.plataformadecisao.kieruntime.evaluation.application.service.KieSnapshotLifecycleService;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieRuntimeIdentity;
import com.plataformadecisao.kieruntime.evaluation.domain.model.SnapshotApplyResult;
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.CompiledKieDmnEvaluatorPort;
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.CompiledKieSnapshotStorePort;
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.KieAuditEventDispatcherPort;
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.KieDmnCompilerPort;
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.KieExecutionRateTrackerPort;
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.KieExperimentSlotStorePort;
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.KieRuntimeMetricsPort;
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.KieShadowEvaluationDispatcherPort;
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.KieSnapshotActivatedHookPort;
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
 * Composição dos beans do contexto hexagonal {@code evaluation} e registro das métricas Micrometer/Prometheus.
 */
@Configuration
public class KieRuntimeBeanConfig {

    @Bean
    Clock systemClock() {
        return Clock.systemUTC();
    }

    @Bean
    KieRuntimeIdentity kieRuntimeIdentity(
        @Value("${app.runtime.engine-key:}") String rawEngineKey,
        @Value("${app.runtime.instance-id:}") String rawInstanceId,
        Clock systemClock
    ) {
        return KieRuntimeIdentity.create(rawEngineKey, rawInstanceId, Instant.now(systemClock));
    }

    @Bean
    @ConditionalOnMissingBean(KieSnapshotActivatedHookPort.class)
    KieSnapshotActivatedHookPort defaultKieSnapshotActivatedHookPort() {
        return KieSnapshotActivatedHookPort.NOOP;
    }

    @Bean
    KieRuntimeMetricsPort kieRuntimeMetricsPort(
        ObjectProvider<MeterRegistry> meterRegistryProvider,
        KieRuntimeIdentity identity,
        CompiledKieSnapshotStorePort snapshotStore
    ) {
        MeterRegistry registry = meterRegistryProvider.getIfAvailable();
        if (registry == null) {
            return KieRuntimeMetricsPort.NOOP;
        }

        Gauge.builder(
                "plataforma_decisao_kie_active_rule_version",
                snapshotStore,
                store -> store.current().map(snapshot -> snapshot.metadata().versionNumber()).orElse(0)
            )
            .description("Versão DMN publicada atualmente pré-compilada em memória (0 quando ausente)")
            .tag("engineKey", identity.configuredEngineKey().value())
            .tag("instanceId", identity.instanceId())
            .register(registry);

        return new KieRuntimeMetricsPort() {
            @Override
            public void recordEvaluation(String engineKey, boolean hasErrors, long durationMicros) {
                Counter.builder("plataforma_decisao_kie_evaluations_total")
                    .tag("engineKey", engineKey)
                    .tag("hasErrors", String.valueOf(hasErrors))
                    .register(registry)
                    .increment();

                Timer.builder("plataforma_decisao_kie_evaluation_duration_seconds")
                    .tag("engineKey", engineKey)
                    .register(registry)
                    .record(durationMicros, TimeUnit.MICROSECONDS);
            }

            @Override
            public void recordCompilation(String engineKey, long durationMicros) {
                Timer.builder("plataforma_decisao_kie_compilation_duration_seconds")
                    .tag("engineKey", engineKey)
                    .register(registry)
                    .record(durationMicros, TimeUnit.MICROSECONDS);
            }

            @Override
            public void recordReloadOutcome(String engineKey, SnapshotApplyResult outcome) {
                Counter.builder("plataforma_decisao_kie_reloads_total")
                    .tag("engineKey", engineKey)
                    .tag("outcome", outcome.name())
                    .register(registry)
                    .increment();
            }
        };
    }

    @Bean
    KieRuntimeEvaluationService kieRuntimeEvaluationService(
        KieRuntimeIdentity identity,
        CompiledKieSnapshotStorePort snapshotStore,
        CompiledKieDmnEvaluatorPort evaluatorPort,
        KieRuntimeMetricsPort metricsPort,
        KieExecutionRateTrackerPort executionRateTracker,
        ObjectProvider<KieExperimentSlotStorePort> experimentSlotStoreProvider,
        ObjectProvider<KieShadowEvaluationDispatcherPort> shadowDispatcherProvider,
        ObjectProvider<KieAuditEventDispatcherPort> auditDispatcherProvider,
        @Value("${app.audit.masking-salt:local-dev-salt}") String maskingSalt,
        @Value("${app.audit.include-trace:true}") boolean includeTrace,
        @Value("${app.runtime.node-name:}") String nodeName,
        @Value("${app.runtime.pod-namespace:}") String podNamespace
    ) {
        KieRuntimeEvaluationService service = new KieRuntimeEvaluationService(
            identity,
            snapshotStore,
            evaluatorPort,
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
    KieSnapshotLifecycleService kieSnapshotLifecycleService(
        KieRuntimeIdentity identity,
        CompiledKieSnapshotStorePort snapshotStore,
        KieDmnCompilerPort compilerPort,
        KieSnapshotActivatedHookPort activatedHook,
        KieRuntimeMetricsPort metricsPort,
        Clock systemClock
    ) {
        return new KieSnapshotLifecycleService(
            identity,
            snapshotStore,
            compilerPort,
            activatedHook,
            metricsPort,
            systemClock
        );
    }
}
