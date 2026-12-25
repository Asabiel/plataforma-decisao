package com.plataformadecisao.kieruntime.async.domain.port;

import com.plataformadecisao.kieruntime.evaluation.domain.model.KieEvaluationOutcome;

public interface KieAsyncResultPublisherPort {
    void publishCompleted(
            String topic,
            String partitionKey,
            String requestId,
            String correlationId,
            KieEvaluationOutcome outcome
    );
}
