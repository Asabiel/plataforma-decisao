package com.plataformadecisao.kieruntime.async.application.service;

import com.plataformadecisao.core.resilience.BoundedTtlCache;
import com.plataformadecisao.kieruntime.async.domain.model.KieAsyncEvaluationCommand;
import com.plataformadecisao.kieruntime.async.domain.port.KieAsyncResultPublisherPort;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieEvaluationCommand;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieEvaluationOutcome;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieRuntimeIdentity;
import com.plataformadecisao.kieruntime.evaluation.domain.port.in.EvaluateKieDmnUseCase;

import java.time.Clock;
import java.time.Duration;
import java.util.Objects;
import java.util.Set;

public class KieAsyncEvaluationService {

    public static final int DEDUP_MAX_SIZE = 10_000;
    public static final Duration DEDUP_TTL = Duration.ofMinutes(10);

    private final KieRuntimeIdentity identity;
    private final EvaluateKieDmnUseCase evaluateUseCase;
    private final KieAsyncResultPublisherPort publisher;
    private final String defaultOutputTopic;
    private final Set<String> allowedReplyTopics;
    private final BoundedTtlCache<String, Boolean> processedEvents;

    public KieAsyncEvaluationService(
            KieRuntimeIdentity identity,
            EvaluateKieDmnUseCase evaluateUseCase,
            KieAsyncResultPublisherPort publisher,
            String defaultOutputTopic,
            Set<String> allowedReplyTopics,
            Clock clock
    ) {
        this.identity = Objects.requireNonNull(identity);
        this.evaluateUseCase = Objects.requireNonNull(evaluateUseCase);
        this.publisher = Objects.requireNonNull(publisher);
        this.defaultOutputTopic = Objects.requireNonNull(defaultOutputTopic);
        this.allowedReplyTopics = allowedReplyTopics == null || allowedReplyTopics.isEmpty()
                ? Set.of(defaultOutputTopic)
                : Set.copyOf(allowedReplyTopics);
        this.processedEvents = new BoundedTtlCache<>(DEDUP_MAX_SIZE, DEDUP_TTL, clock);
    }

    public boolean process(KieAsyncEvaluationCommand cmd) {
        if (cmd == null || cmd.eventId() == null || cmd.eventId().isBlank()
                || cmd.engineType() == null || cmd.engineKey() == null) {
            throw new IllegalArgumentException("Payload de avaliação assíncrona DMN inválido.");
        }
        if (!KieRuntimeIdentity.ENGINE_TYPE.equalsIgnoreCase(cmd.engineType())
                || !identity.configuredEngineKey().value().equals(cmd.engineKey())) {
            return false;
        }
        String targetTopic = defaultOutputTopic;
        if (cmd.replyTopic() != null && !cmd.replyTopic().isBlank()) {
            String candidate = cmd.replyTopic().trim();
            if (!allowedReplyTopics.contains(candidate)) {
                throw new IllegalArgumentException("replyTopic fora da allowlist permitida: " + candidate);
            }
            targetTopic = candidate;
        }
        if (!processedEvents.putIfAbsentValid(cmd.eventId(), Boolean.TRUE)) {
            return false;
        }
        KieEvaluationOutcome outcome = evaluateUseCase.evaluate(new KieEvaluationCommand(
                cmd.input(),
                cmd.decisionNames().isEmpty() ? null : cmd.decisionNames(),
                cmd.routingKey(),
                cmd.correlationId()
        ));
        String keyPart = cmd.routingKey() != null && !cmd.routingKey().isBlank() ? cmd.routingKey() : cmd.correlationId();
        String partitionKey = KieRuntimeIdentity.ENGINE_TYPE + ":" + cmd.engineKey() + ":" + (keyPart == null ? cmd.requestId() : keyPart);
        publisher.publishCompleted(targetTopic, partitionKey, cmd.requestId(), cmd.correlationId(), outcome);
        return true;
    }
}
