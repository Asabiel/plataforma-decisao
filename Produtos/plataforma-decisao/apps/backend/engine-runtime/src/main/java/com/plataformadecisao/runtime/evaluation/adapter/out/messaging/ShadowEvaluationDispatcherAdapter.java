package com.plataformadecisao.runtime.evaluation.adapter.out.messaging;

import com.plataformadecisao.core.audit.AuditPolicy;
import com.plataformadecisao.core.audit.PiiMasker;
import com.plataformadecisao.core.evaluation.EvaluationResult;
import com.plataformadecisao.core.evaluation.RuleEvaluator;
import com.plataformadecisao.core.experiment.ExperimentPolicy;
import com.plataformadecisao.core.experiment.ShadowComparisonDiff;
import com.plataformadecisao.core.experiment.ShadowComparisonDiff.ShadowDiffResult;
import com.plataformadecisao.runtime.evaluation.domain.model.ActiveRuleSnapshot;
import com.plataformadecisao.runtime.evaluation.domain.port.out.ShadowEvaluationDispatcherPort;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PreDestroy;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Executa a variante {@code Challenger} em background (pool limitado) no modo SHADOW (US-022, RN-008, RN-023).
 * Nunca propaga exceção ao chamador e não incrementa {@code executionsLastMinute}.
 */
@Component
public class ShadowEvaluationDispatcherAdapter implements ShadowEvaluationDispatcherPort {

    private static final Logger log = LoggerFactory.getLogger(ShadowEvaluationDispatcherAdapter.class);

    private final ThreadPoolExecutor executor;
    private final RuleEvaluator ruleEvaluator;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final MeterRegistry meterRegistry;
    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    private final String shadowTopic;
    private final double shadowSampleRate;
    private final String maskingSalt;

    public ShadowEvaluationDispatcherAdapter(
        RuleEvaluator ruleEvaluator,
        ObjectProvider<KafkaTemplate<String, String>> kafkaTemplateProvider,
        ObjectProvider<MeterRegistry> meterRegistryProvider,
        @Value("${app.kafka.topics.experiments-shadow:plataforma-decisao.experiments.shadow.v1}") String shadowTopic,
        @Value("${app.experiment.shadow-queue-capacity:2048}") int queueCapacity,
        @Value("${app.experiment.shadow-sample-rate:0.1}") double shadowSampleRate,
        @Value("${app.audit.masking-salt:local-dev-salt}") String maskingSalt
    ) {
        this.ruleEvaluator = ruleEvaluator;
        this.kafkaTemplate = kafkaTemplateProvider.getIfAvailable();
        this.meterRegistry = meterRegistryProvider.getIfAvailable();
        this.shadowTopic = shadowTopic;
        this.shadowSampleRate = Math.max(0.0, Math.min(1.0, shadowSampleRate));
        this.maskingSalt = maskingSalt == null ? "" : maskingSalt;
        this.executor = new ThreadPoolExecutor(
            2, 2, 0L, TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(Math.max(16, queueCapacity)),
            r -> {
                Thread t = new Thread(r, "runtime-shadow-worker");
                t.setDaemon(true);
                return t;
            },
            new ThreadPoolExecutor.AbortPolicy()
        );
    }

    @Override
    public void dispatch(
        ExperimentPolicy policy,
        ActiveRuleSnapshot championSnapshot,
        ActiveRuleSnapshot challengerSnapshot,
        Map<String, Object> rawInput,
        String decisionId,
        Map<String, Object> championOutput,
        boolean championMatched,
        String championRuleId,
        double championTimeMs
    ) {
        try {
            executor.execute(() -> runShadow(policy, championSnapshot, challengerSnapshot, rawInput, decisionId,
                championOutput, championMatched, championRuleId, championTimeMs));
        } catch (RejectedExecutionException ex) {
            incrementCounter("plataforma_decisao_shadow_dropped_total", policy.engineKey());
        }
    }

    private void runShadow(
        ExperimentPolicy policy,
        ActiveRuleSnapshot championSnapshot,
        ActiveRuleSnapshot challengerSnapshot,
        Map<String, Object> rawInput,
        String decisionId,
        Map<String, Object> championOutput,
        boolean championMatched,
        String championRuleId,
        double championTimeMs
    ) {
        try {
            EvaluationResult challResult = ruleEvaluator.evaluate(
                challengerSnapshot.ruleDefinition(), challengerSnapshot.contract(), rawInput
            );
            double challMs = Math.round((challResult.durationMicros() / 1_000.0) * 1000.0) / 1000.0;
            ShadowDiffResult diff = ShadowComparisonDiff.compare(
                championOutput, challResult.output(), championMatched, challResult.matched(),
                championRuleId, challResult.appliedRuleId()
            );
            if (diff.divergent()) {
                incrementCounter("plataforma_decisao_shadow_divergences_total", policy.engineKey());
            }
            boolean shouldPublish = diff.divergent() || ThreadLocalRandom.current().nextDouble() < shadowSampleRate;
            if (!shouldPublish || kafkaTemplate == null) {
                return;
            }
            AuditPolicy ap = championSnapshot.auditPolicy();
            Map<String, Object> champMasked = PiiMasker.maskMap(championOutput, ap.maskedFieldSet(), ap.maskingMode(), maskingSalt);
            Map<String, Object> challMasked = PiiMasker.maskMap(challResult.output(), ap.maskedFieldSet(), ap.maskingMode(), maskingSalt);

            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("comparisonId", UUID.randomUUID().toString());
            payload.put("experimentId", policy.experimentId());
            payload.put("engineType", "NATIVE");
            payload.put("engineKey", policy.engineKey());
            payload.put("decisionId", decisionId);
            payload.put("championVersion", championSnapshot.versionNumber());
            payload.put("challengerVersion", challengerSnapshot.versionNumber());
            payload.put("divergent", diff.divergent());
            payload.put("championSummary", champMasked);
            payload.put("challengerSummary", challMasked);
            payload.put("diffFields", diff.diffFields());
            payload.put("championTimeMs", championTimeMs);
            payload.put("challengerTimeMs", challMs);
            payload.put("occurredAt", Instant.now().toString());

            Map<String, Object> envelope = Map.of(
                "eventId", String.valueOf(payload.get("comparisonId")),
                "eventType", "plataforma-decisao.experiments.shadow.compared",
                "eventVersion", "1.0",
                "occurredAt", String.valueOf(payload.get("occurredAt")),
                "source", "engine-runtime",
                "payload", payload
            );
            kafkaTemplate.send(shadowTopic, "NATIVE:" + policy.engineKey(), jsonMapper.writeValueAsString(envelope));
        } catch (RuntimeException ex) {
            incrementCounter("plataforma_decisao_shadow_dropped_total", policy.engineKey());
            log.debug("Falha em execução shadow (ignorada para preservar RN-008): {}", ex.getMessage());
        }
    }

    private void incrementCounter(String name, String engineKey) {
        if (meterRegistry != null) {
            meterRegistry.counter(name, "engineKey", engineKey == null ? "unknown" : engineKey).increment();
        }
    }

    @PreDestroy
    void shutdown() {
        executor.shutdownNow();
    }
}
