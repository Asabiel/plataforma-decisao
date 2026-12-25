package com.plataformadecisao.runtime.evaluation.adapter.out.messaging;

import com.plataformadecisao.core.audit.DecisionAuditRecord;
import com.plataformadecisao.runtime.evaluation.domain.port.out.AuditEventDispatcherPort;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PreDestroy;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Dispatcher assíncrono não-bloqueante para {@code plataforma-decisao.decisions.audit.v1} (US-024, RN-008, RN-025).
 * Fila limitada; quando cheia ou Kafka indisponível, descarta com métrica sem degradar a resposta síncrona.
 */
@Component
public class KafkaAuditEventDispatcherAdapter implements AuditEventDispatcherPort {

    private static final Logger log = LoggerFactory.getLogger(KafkaAuditEventDispatcherAdapter.class);

    private final BlockingQueue<DecisionAuditRecord> queue;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final MeterRegistry meterRegistry;
    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    private final String topic;
    private final boolean enabled;
    private final Thread worker;
    private volatile boolean running = true;

    public KafkaAuditEventDispatcherAdapter(
        ObjectProvider<KafkaTemplate<String, String>> kafkaTemplateProvider,
        ObjectProvider<MeterRegistry> meterRegistryProvider,
        @Value("${app.kafka.topics.decisions-audit:plataforma-decisao.decisions.audit.v1}") String topic,
        @Value("${app.audit.enabled:true}") boolean enabled,
        @Value("${app.audit.queue-capacity:4096}") int queueCapacity
    ) {
        this.kafkaTemplate = kafkaTemplateProvider.getIfAvailable();
        this.meterRegistry = meterRegistryProvider.getIfAvailable();
        this.topic = topic;
        this.enabled = enabled;
        this.queue = new ArrayBlockingQueue<>(Math.max(16, queueCapacity));
        this.worker = Thread.ofPlatform().daemon(true).name("runtime-audit-dispatcher").start(this::drainLoop);
    }

    @Override
    public void enqueue(DecisionAuditRecord record) {
        if (!enabled || record == null) {
            return;
        }
        if (!queue.offer(record)) {
            incrementCounter("plataforma_decisao_audit_dropped_total", record.engineKey());
        }
    }

    private void drainLoop() {
        while (running || !queue.isEmpty()) {
            try {
                DecisionAuditRecord rec = queue.poll(200, TimeUnit.MILLISECONDS);
                if (rec == null) {
                    continue;
                }
                if (kafkaTemplate == null) {
                    incrementCounter("plataforma_decisao_audit_dropped_total", rec.engineKey());
                    continue;
                }
                Map<String, Object> envelope = new LinkedHashMap<>();
                envelope.put("eventId", rec.decisionId());
                envelope.put("eventType", "plataforma-decisao.decisions.evaluated.audit");
                envelope.put("eventVersion", "1.0");
                envelope.put("occurredAt", Instant.now().toString());
                envelope.put("source", "engine-runtime");
                envelope.put("correlationId", rec.correlationId());
                envelope.put("aggregateId", rec.decisionId());
                envelope.put("payload", rec);
                String json = jsonMapper.writeValueAsString(envelope);
                kafkaTemplate.send(topic, rec.engineType() + ":" + rec.engineKey(), json);
                incrementCounter("plataforma_decisao_audit_emitted_total", rec.engineKey());
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                break;
            } catch (RuntimeException ex) {
                log.debug("Falha ao emitir auditoria no Kafka (não-bloqueante): {}", ex.getMessage());
            }
        }
    }

    private void incrementCounter(String name, String engineKey) {
        if (meterRegistry != null) {
            meterRegistry.counter(name, "engineKey", engineKey == null ? "unknown" : engineKey).increment();
        }
    }

    @PreDestroy
    void shutdown() {
        running = false;
        worker.interrupt();
    }
}
