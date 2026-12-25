package com.plataformadecisao.kieruntime.evaluation.adapter.out.messaging;

import com.plataformadecisao.core.audit.AuditPolicy;
import com.plataformadecisao.core.audit.PiiMasker;
import com.plataformadecisao.core.experiment.ExperimentPolicy;
import com.plataformadecisao.core.experiment.ShadowComparisonDiff;
import com.plataformadecisao.core.experiment.ShadowComparisonDiff.ShadowDiffResult;
import com.plataformadecisao.kieruntime.evaluation.domain.model.CompiledKieSnapshot;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieEvaluationResult;
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.CompiledKieDmnEvaluatorPort;
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.KieShadowEvaluationDispatcherPort;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PreDestroy;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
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

@Component
public class KieShadowEvaluationDispatcherAdapter implements KieShadowEvaluationDispatcherPort {

    private static final Logger log = LoggerFactory.getLogger(KieShadowEvaluationDispatcherAdapter.class);

    private final ThreadPoolExecutor executor;
    private final CompiledKieDmnEvaluatorPort evaluatorPort;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final MeterRegistry meterRegistry;
    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    private final String shadowTopic;
    private final double shadowSampleRate;
    private final String maskingSalt;

    public KieShadowEvaluationDispatcherAdapter(
        CompiledKieDmnEvaluatorPort evaluatorPort,
        ObjectProvider<KafkaTemplate<String, String>> kafkaTemplateProvider,
        ObjectProvider<MeterRegistry> meterRegistryProvider,
        @Value("${app.kafka.topics.experiments-shadow:plataforma-decisao.experiments.shadow.v1}") String shadowTopic,
        @Value("${app.experiment.shadow-queue-capacity:2048}") int queueCapacity,
        @Value("${app.experiment.shadow-sample-rate:0.1}") double shadowSampleRate,
        @Value("${app.audit.masking-salt:local-dev-salt}") String maskingSalt
    ) {
        this.evaluatorPort = evaluatorPort;
        this.kafkaTemplate = kafkaTemplateProvider.getIfAvailable();
        this.meterRegistry = meterRegistryProvider.getIfAvailable();
        this.shadowTopic = shadowTopic;
        this.shadowSampleRate = Math.max(0.0, Math.min(1.0, shadowSampleRate));
        this.maskingSalt = maskingSalt == null ? "" : maskingSalt;
        this.executor = new ThreadPoolExecutor(
            2, 2, 0L, TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(Math.max(16, queueCapacity)),
            r -> {
                Thread t = new Thread(r, "kie-shadow-worker");
                t.setDaemon(true);
                return t;
            },
            new ThreadPoolExecutor.AbortPolicy()
        );
    }

    @Override
    public void dispatch(
        ExperimentPolicy policy,
        CompiledKieSnapshot championSnapshot,
        CompiledKieSnapshot challengerSnapshot,
        Map<String, Object> rawInput,
        List<String> decisionNames,
        String decisionId,
        Map<String, Object> championOutputs,
        boolean championHasErrors,
        double championTimeMs
    ) {
        try {
            executor.execute(() -> runShadow(policy, championSnapshot, challengerSnapshot, rawInput, decisionNames,
                decisionId, championOutputs, championHasErrors, championTimeMs));
        } catch (RejectedExecutionException ex) {
            incrementCounter("plataforma_decisao_shadow_dropped_total", policy.engineKey());
        }
    }

    private void runShadow(
        ExperimentPolicy policy,
        CompiledKieSnapshot championSnapshot,
        CompiledKieSnapshot challengerSnapshot,
        Map<String, Object> rawInput,
        List<String> decisionNames,
        String decisionId,
        Map<String, Object> championOutputs,
        boolean championHasErrors,
        double championTimeMs
    ) {
        try {
            KieEvaluationResult challResult = evaluatorPort.evaluate(challengerSnapshot, rawInput, decisionNames);
            double challMs = Math.round((challResult.durationMicros() / 1_000.0) * 1000.0) / 1000.0;
            ShadowDiffResult diff = ShadowComparisonDiff.compare(
                championOutputs, challResult.outputs(), !championHasErrors, !challResult.hasErrors(), null, null
            );
            if (diff.divergent()) {
                incrementCounter("plataforma_decisao_shadow_divergences_total", policy.engineKey());
            }
            boolean shouldPublish = diff.divergent() || ThreadLocalRandom.current().nextDouble() < shadowSampleRate;
            if (!shouldPublish || kafkaTemplate == null) {
                return;
            }
            AuditPolicy ap = championSnapshot.metadata().auditPolicy();
            Map<String, Object> champMasked = PiiMasker.maskMap(championOutputs, ap.maskedFieldSet(), ap.maskingMode(), maskingSalt);
            Map<String, Object> challMasked = PiiMasker.maskMap(challResult.outputs(), ap.maskedFieldSet(), ap.maskingMode(), maskingSalt);

            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("comparisonId", UUID.randomUUID().toString());
            payload.put("experimentId", policy.experimentId());
            payload.put("engineType", "APACHE_KIE_DMN");
            payload.put("engineKey", policy.engineKey());
            payload.put("decisionId", decisionId);
            payload.put("championVersion", championSnapshot.metadata().versionNumber());
            payload.put("challengerVersion", challengerSnapshot.metadata().versionNumber());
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
                "source", "kie-engine-runtime",
                "payload", payload
            );
            kafkaTemplate.send(shadowTopic, "APACHE_KIE_DMN:" + policy.engineKey(), jsonMapper.writeValueAsString(envelope));
        } catch (RuntimeException ex) {
            incrementCounter("plataforma_decisao_shadow_dropped_total", policy.engineKey());
            log.debug("Falha em execução shadow DMN (ignorada para preservar RN-008): {}", ex.getMessage());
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
