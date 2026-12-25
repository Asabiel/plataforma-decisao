package com.plataformadecisao.controlplane.ai.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class AiModels {

    private AiModels() {
    }

    public record AiDraftSuggestion(
        String auditId,
        String engineType,
        String engineKey,
        String modelUsed,
        long latencyMs,
        String promptSanitized,
        int redactedPiiCount,
        boolean validationPassed,
        List<String> validationIssues,
        Map<String, Object> suggestedNativeRules,
        String suggestedDmnXml,
        String explanation
    ) {
    }

    public record SuggestedScenario(
        String name,
        String description,
        Map<String, Object> input,
        Map<String, Object> expectedOutput
    ) {
    }

    public record AiScenarioSuggestion(
        String auditId,
        String engineType,
        String engineKey,
        String modelUsed,
        long latencyMs,
        String promptSanitized,
        int redactedPiiCount,
        List<SuggestedScenario> scenarios
    ) {
    }

    public record AiAuthoringAuditRecord(
        String id,
        String tenantId,
        String engineType,
        String engineKey,
        String actionType,
        String actorId,
        String modelUsed,
        String promptHashSha256,
        String sanitizedPromptPreview,
        int redactedPiiCount,
        boolean validationPassed,
        long latencyMs,
        String status,
        Instant createdAt
    ) {
    }

    public record LlmCompletion(String content, String modelUsed, long latencyMs) {
    }
}
