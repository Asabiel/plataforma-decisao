package com.plataformadecisao.runtime.async.domain.port;

import com.plataformadecisao.runtime.evaluation.domain.model.RuntimeEvaluationOutcome;

public interface AsyncResultPublisherPort {
    void publishCompleted(
            String topic,
            String partitionKey,
            String requestId,
            String correlationId,
            RuntimeEvaluationOutcome outcome
    );
}
