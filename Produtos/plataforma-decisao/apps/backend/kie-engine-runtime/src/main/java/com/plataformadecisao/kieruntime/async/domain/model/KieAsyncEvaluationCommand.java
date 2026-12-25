package com.plataformadecisao.kieruntime.async.domain.model;

import java.util.List;
import java.util.Map;

public record KieAsyncEvaluationCommand(
        String eventId,
        String requestId,
        String correlationId,
        String engineType,
        String engineKey,
        String routingKey,
        String replyTopic,
        List<String> decisionNames,
        Map<String, Object> input
) {
    public KieAsyncEvaluationCommand {
        decisionNames = decisionNames == null ? List.of() : List.copyOf(decisionNames);
        input = input == null ? Map.of() : Map.copyOf(input);
    }
}
