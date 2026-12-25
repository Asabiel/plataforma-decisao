package com.plataformadecisao.controlplane.ai.application.service;

import com.plataformadecisao.controlplane.ai.domain.exception.AiExceptions.AiRateLimitExceededException;
import com.plataformadecisao.controlplane.ai.domain.model.AiModels.AiAuthoringAuditRecord;
import com.plataformadecisao.controlplane.ai.domain.model.AiModels.AiDraftSuggestion;
import com.plataformadecisao.controlplane.ai.domain.model.AiModels.AiScenarioSuggestion;
import com.plataformadecisao.controlplane.ai.domain.model.AiModels.LlmCompletion;
import com.plataformadecisao.controlplane.ai.domain.model.AiModels.SuggestedScenario;
import com.plataformadecisao.controlplane.ai.domain.port.out.AiPorts.AiAuditRepositoryPort;
import com.plataformadecisao.controlplane.ai.domain.port.out.AiPorts.LlmProviderPort;
import com.plataformadecisao.controlplane.engine.domain.exception.EngineNotFoundException;
import com.plataformadecisao.controlplane.engine.domain.model.DecisionEngine;
import com.plataformadecisao.controlplane.engine.domain.port.out.EngineRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieEngineNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.DmnModelValidatorPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieEngineRepositoryPort;
import com.plataformadecisao.controlplane.tenant.application.service.TenantContextHolder;
import com.plataformadecisao.core.analysis.DecisionTableStaticAnalyzer;
import com.plataformadecisao.core.analysis.RuleAnalysisFinding;
import com.plataformadecisao.core.analysis.StaticAnalysisReport;
import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.ml.MlChecksum;
import com.plataformadecisao.core.resilience.SimpleRateLimiter;
import com.plataformadecisao.core.rule.DecisionTableDefinition;
import com.plataformadecisao.core.rule.RuleContractValidator;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Assistente de autoria por IA sob guardrails rígidos: sanitização de PII, validação determinística,
 * rate limit por usuário e **nunca** publica ou altera versões `PUBLISHED` (US-029, RN-006, RN-030).
 */
public class AiAuthoringService {

    private final EngineRepositoryPort engineRepo;
    private final KieEngineRepositoryPort kieEngineRepo;
    private final DmnModelValidatorPort dmnValidator;
    private final LlmProviderPort llmProvider;
    private final AiAuditRepositoryPort auditRepo;
    private final JsonMapper jsonMapper;
    private final int rateLimitPerMinute;
    private final Clock clock;
    private final ConcurrentHashMap<String, SimpleRateLimiter> limiters = new ConcurrentHashMap<>();

    public AiAuthoringService(
        EngineRepositoryPort engineRepo,
        KieEngineRepositoryPort kieEngineRepo,
        DmnModelValidatorPort dmnValidator,
        LlmProviderPort llmProvider,
        AiAuditRepositoryPort auditRepo,
        JsonMapper jsonMapper,
        int rateLimitPerMinute,
        Clock clock
    ) {
        this.engineRepo = engineRepo;
        this.kieEngineRepo = kieEngineRepo;
        this.dmnValidator = dmnValidator;
        this.llmProvider = llmProvider;
        this.auditRepo = auditRepo;
        this.jsonMapper = jsonMapper;
        this.rateLimitPerMinute = Math.max(1, rateLimitPerMinute);
        this.clock = clock;
    }

    public AiDraftSuggestion generateNativeDraft(String engineKey, String rawPrompt, String actorId) {
        enforceRateLimit(actorId);
        DecisionEngine engine = engineRepo.findByEngineKey(new EngineKey(engineKey))
            .orElseThrow(() -> new EngineNotFoundException(engineKey));

        PromptPiiSanitizer.SanitizedPrompt sanitized = PromptPiiSanitizer.sanitize(rawPrompt);
        String systemPrompt = "Gere apenas um JSON de DecisionTableDefinition (hitPolicy, rules, defaultOutput) compatível com o contrato "
            + engine.contract().inputFields() + " -> " + engine.contract().outputFields() + ". Não inclua markdown.";

        LlmCompletion completion = llmProvider.complete(systemPrompt, sanitized.text());
        List<String> issues = new ArrayList<>();
        Map<String, Object> parsedMap = null;
        boolean passed = false;
        try {
            String cleaned = stripCodeFences(completion.content());
            DecisionTableDefinition def = jsonMapper.readValue(cleaned, DecisionTableDefinition.class);
            RuleContractValidator.validateAndNormalize(def, engine.contract());
            StaticAnalysisReport report = DecisionTableStaticAnalyzer.analyze(engine.contract(), def, null, clock.instant());
            for (RuleAnalysisFinding f : report.findings()) {
                issues.add(f.severity() + ": " + f.message());
            }
            parsedMap = jsonMapper.readValue(cleaned, new TypeReference<>() {});
            passed = !report.hasErrors();
        } catch (Exception ex) {
            issues.add("Validação determinística falhou: " + ex.getMessage());
        }

        AiAuthoringAuditRecord audit = saveAudit(
            "NATIVE", engineKey, "GENERATE_DRAFT", actorId,
            completion.modelUsed(), sanitized, passed, completion.latencyMs(),
            passed ? "VALID" : "VALIDATION_FAILED"
        );

        return new AiDraftSuggestion(
            audit.id(), "NATIVE", engineKey, completion.modelUsed(), completion.latencyMs(),
            sanitized.text(), sanitized.redactedCount(), passed, issues, parsedMap, null,
            "Sugestão gerada exclusivamente como rascunho (DRAFT). Revise antes de aplicar."
        );
    }

    public AiDraftSuggestion generateKieDmnDraft(String engineKey, String rawPrompt, String actorId) {
        enforceRateLimit(actorId);
        kieEngineRepo.findByEngineKey(new EngineKey(engineKey))
            .orElseThrow(() -> new KieEngineNotFoundException(engineKey));

        PromptPiiSanitizer.SanitizedPrompt sanitized = PromptPiiSanitizer.sanitize(rawPrompt);
        String systemPrompt = "Gere apenas um XML DMN 1.3 válido sem markdown nem DOCTYPE.";

        LlmCompletion completion = llmProvider.complete(systemPrompt, sanitized.text());
        List<String> issues = new ArrayList<>();
        String xml = stripCodeFences(completion.content());
        boolean passed = false;
        try {
            dmnValidator.validateAndExtractSummary(xml);
            passed = true;
        } catch (Exception ex) {
            issues.add("Validação DMN falhou: " + ex.getMessage());
        }

        AiAuthoringAuditRecord audit = saveAudit(
            "APACHE_KIE_DMN", engineKey, "GENERATE_DRAFT", actorId,
            completion.modelUsed(), sanitized, passed, completion.latencyMs(),
            passed ? "VALID" : "VALIDATION_FAILED"
        );

        return new AiDraftSuggestion(
            audit.id(), "APACHE_KIE_DMN", engineKey, completion.modelUsed(), completion.latencyMs(),
            sanitized.text(), sanitized.redactedCount(), passed, issues, null, xml,
            "Sugestão DMN gerada exclusivamente como rascunho (DRAFT). Revise antes de aplicar."
        );
    }

    public AiScenarioSuggestion generateScenarios(String engineType, String engineKey, String rawPrompt, int count, String actorId) {
        enforceRateLimit(actorId);
        int cappedCount = Math.max(1, Math.min(count, 20));
        if ("APACHE_KIE_DMN".equalsIgnoreCase(engineType)) {
            kieEngineRepo.findByEngineKey(new EngineKey(engineKey))
                .orElseThrow(() -> new KieEngineNotFoundException(engineKey));
        } else {
            engineRepo.findByEngineKey(new EngineKey(engineKey))
                .orElseThrow(() -> new EngineNotFoundException(engineKey));
        }

        PromptPiiSanitizer.SanitizedPrompt sanitized = PromptPiiSanitizer.sanitize(rawPrompt);
        String systemPrompt = "Gere um array JSON com até " + cappedCount + " cenários de teste {name, description, input, expectedOutput}.";
        LlmCompletion completion = llmProvider.complete(systemPrompt, sanitized.text());

        List<SuggestedScenario> scenarios;
        boolean passed;
        try {
            String cleaned = stripCodeFences(completion.content());
            scenarios = jsonMapper.readValue(cleaned, new TypeReference<>() {});
            passed = scenarios != null && !scenarios.isEmpty();
        } catch (Exception ex) {
            scenarios = List.of();
            passed = false;
        }

        AiAuthoringAuditRecord audit = saveAudit(
            engineType, engineKey, "GENERATE_SCENARIOS", actorId,
            completion.modelUsed(), sanitized, passed, completion.latencyMs(),
            passed ? "VALID" : "VALIDATION_FAILED"
        );

        return new AiScenarioSuggestion(
            audit.id(), engineType, engineKey, completion.modelUsed(), completion.latencyMs(),
            sanitized.text(), sanitized.redactedCount(), scenarios
        );
    }

    public List<AiAuthoringAuditRecord> listAudit(String engineKey, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, Math.min(size, 100));
        return auditRepo.findByTenant(TenantContextHolder.currentId(), engineKey, safePage, safeSize);
    }

    private void enforceRateLimit(String actorId) {
        String key = TenantContextHolder.currentId() + ":" + (actorId == null || actorId.isBlank() ? "anonymous" : actorId);
        SimpleRateLimiter limiter = limiters.computeIfAbsent(key, k -> new SimpleRateLimiter(rateLimitPerMinute, Duration.ofMinutes(1), clock));
        if (!limiter.tryAcquire()) {
            throw new AiRateLimitExceededException("Limite de requisições ao assistente IA excedido (" + rateLimitPerMinute + "/min).");
        }
    }

    private AiAuthoringAuditRecord saveAudit(
        String engineType, String engineKey, String actionType, String actorId,
        String modelUsed, PromptPiiSanitizer.SanitizedPrompt sanitized, boolean passed, long latencyMs, String status
    ) {
        String hash = MlChecksum.computeSha256(sanitized.text().getBytes(StandardCharsets.UTF_8));
        String preview = sanitized.text().length() > 240 ? sanitized.text().substring(0, 240) : sanitized.text();
        return auditRepo.save(new AiAuthoringAuditRecord(
            null, TenantContextHolder.currentId(), engineType, engineKey, actionType, actorId,
            modelUsed, hash, preview, sanitized.redactedCount(), passed, latencyMs, status, clock.instant()
        ));
    }

    private static String stripCodeFences(String raw) {
        if (raw == null) {
            return "";
        }
        String trimmed = raw.trim();
        if (trimmed.startsWith("```")) {
            int firstNewline = trimmed.indexOf('\n');
            if (firstNewline > 0) {
                trimmed = trimmed.substring(firstNewline + 1);
            }
            if (trimmed.endsWith("```")) {
                trimmed = trimmed.substring(0, trimmed.length() - 3);
            }
        }
        return trimmed.trim();
    }
}
