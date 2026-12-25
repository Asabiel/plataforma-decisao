package com.plataformadecisao.runtime.async.domain.model;

import java.util.Map;

public record AsyncEvaluationCommand(
        String eventId,
        String requestId,
        String correlationId,
        String engineType,
        String engineKey,
        String routingKey,
        String replyTopic,
        Map<String, Object> input
) {
    public AsyncEvaluationCommand {
        input = input == null ? Map.of() : Map.copyOf(input);
    }
}
