package com.plataformadecisao.controlplane.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.plataformadecisao.controlplane.ai.application.service.AiAuthoringService;
import com.plataformadecisao.controlplane.ai.application.service.CounterfactualService;
import com.plataformadecisao.controlplane.ai.application.service.PromptPiiSanitizer;
import com.plataformadecisao.controlplane.ai.domain.exception.AiExceptions.AiProviderDisabledException;
import com.plataformadecisao.controlplane.ai.domain.exception.AiExceptions.AiProviderUnavailableException;
import com.plataformadecisao.controlplane.ai.domain.exception.AiExceptions.AiRateLimitExceededException;
import com.plataformadecisao.controlplane.ai.domain.exception.AiExceptions.InvalidCounterfactualRequestException;
import com.plataformadecisao.controlplane.ai.domain.model.AiModels.AiAuthoringAuditRecord;
import com.plataformadecisao.controlplane.ai.domain.model.AiModels.AiDraftSuggestion;
import com.plataformadecisao.controlplane.ai.domain.model.AiModels.AiScenarioSuggestion;
import com.plataformadecisao.controlplane.ai.domain.model.AiModels.LlmCompletion;
import com.plataformadecisao.controlplane.ai.domain.port.out.AiPorts.AiAuditRepositoryPort;
import com.plataformadecisao.controlplane.ai.domain.port.out.AiPorts.LlmProviderPort;
import com.plataformadecisao.controlplane.engine.domain.exception.EngineNotFoundException;
import com.plataformadecisao.controlplane.engine.domain.model.DecisionEngine;
import com.plataformadecisao.controlplane.engine.domain.port.out.EngineRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnDraftNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnPublishedSnapshotNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieEngineNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnDraft;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnEvaluationResult;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnModelSummary;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnSnapshot;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieEngine;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.DmnModelValidatorPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnDraftRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnEvaluatorPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnSnapshotRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieEngineRepositoryPort;
import com.plataformadecisao.controlplane.publication.domain.model.RuleSnapshot;
import com.plataformadecisao.controlplane.publication.domain.port.out.RuleSnapshotRepositoryPort;
import com.plataformadecisao.controlplane.ruleset.domain.exception.RuleDraftNotFoundException;
import com.plataformadecisao.controlplane.ruleset.domain.model.RuleDraft;
import com.plataformadecisao.controlplane.ruleset.domain.port.out.RuleDraftRepositoryPort;
import com.plataformadecisao.controlplane.sandbox.domain.exception.PublishedSnapshotNotFoundException;
import com.plataformadecisao.core.engine.EngineContract;
import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.engine.FieldType;
import com.plataformadecisao.core.engine.InputFieldDefinition;
import com.plataformadecisao.core.engine.OutputFieldDefinition;
import com.plataformadecisao.core.explainability.CounterfactualRequest;
import com.plataformadecisao.core.explainability.CounterfactualResult;
import com.plataformadecisao.core.explainability.MutableFieldConstraint;
import com.plataformadecisao.core.rule.ConditionOperator;
import com.plataformadecisao.core.rule.DecisionRule;
import com.plataformadecisao.core.rule.DecisionTableDefinition;
import com.plataformadecisao.core.rule.HitPolicy;
import com.plataformadecisao.core.rule.RuleCondition;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.json.JsonMapper;

class AiAuthoringServicesTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-25T12:00:00Z"), ZoneOffset.UTC);

    @Test
    void shouldSanitizeAllPiiTypesAndValidateExceptionCodes() {
        var res = PromptPiiSanitizer.sanitize(
            "Cliente cpf 123.456.789-00 cnpj 12.345.678/0001-99 email user@test.com tel (11) 99999-8888"
        );
        assertThat(res.redactedCount()).isGreaterThanOrEqualTo(4);
        assertThat(res.text())
            .contains("[REDACTED_CPF]", "[REDACTED_CNPJ]", "[REDACTED_EMAIL]", "[REDACTED_PHONE]")
            .doesNotContain("123.456.789-00", "user@test.com");
        assertThat(PromptPiiSanitizer.sanitize(null).text()).isEmpty();
        assertThat(PromptPiiSanitizer.sanitize("").redactedCount()).isZero();
        var exactTwo = PromptPiiSanitizer.sanitize("cpf 123.456.789-00 email a@b.com");
        assertThat(exactTwo.redactedCount()).isEqualTo(2);

        assertThat(new AiProviderDisabledException("x").getCode()).isEqualTo("AI_PROVIDER_DISABLED");
        assertThat(new AiRateLimitExceededException("x").getCode()).isEqualTo("AI_RATE_LIMIT_EXCEEDED");
        assertThat(new AiProviderUnavailableException("x").getCode()).isEqualTo("AI_PROVIDER_UNAVAILABLE");
        assertThat(new InvalidCounterfactualRequestException("x").getCode()).isEqualTo("INVALID_COUNTERFACTUAL_REQUEST");
    }

    @Test
    void shouldGenerateValidatedNativeAndKieDraftsEnforceRateLimitAndListAudit() {
        EngineRepositoryPort engineRepo = mock(EngineRepositoryPort.class);
        KieEngineRepositoryPort kieRepo = mock(KieEngineRepositoryPort.class);
        DmnModelValidatorPort dmnValidator = mock(DmnModelValidatorPort.class);
        LlmProviderPort llm = mock(LlmProviderPort.class);
        AiAuditRepositoryPort auditRepo = mock(AiAuditRepositoryPort.class);
        JsonMapper mapper = JsonMapper.builder().build();

        EngineContract contract = new EngineContract(
            List.of(new InputFieldDefinition("score", FieldType.NUMBER, true, "score")),
            List.of(new OutputFieldDefinition("decisao", FieldType.STRING, "decisao"))
        );
        DecisionEngine engine = new DecisionEngine("e1", new EngineKey("credito"), "Credito", "desc", contract, 1, 0L, CLOCK.instant(), CLOCK.instant());
        KieEngine kie = KieEngine.createNew("k1", new EngineKey("credito-dmn"), "DMN", "desc", "https://example.com/dmn", "name", CLOCK.instant());

        when(engineRepo.findByEngineKey(new EngineKey("credito"))).thenReturn(Optional.of(engine));
        when(kieRepo.findByEngineKey(new EngineKey("credito-dmn"))).thenReturn(Optional.of(kie));
        when(auditRepo.save(any())).thenAnswer(i -> {
            AiAuthoringAuditRecord r = i.getArgument(0);
            return new AiAuthoringAuditRecord("aud-1", r.tenantId(), r.engineType(), r.engineKey(), r.actionType(),
                r.actorId(), r.modelUsed(), r.promptHashSha256(), r.sanitizedPromptPreview(),
                r.redactedPiiCount(), r.validationPassed(), r.latencyMs(), r.status(), r.createdAt());
        });

        String validTableJson = """
            ```json
            {"hitPolicy":"FIRST","rules":[{"id":"r1","order":0,"priority":0,"description":"ok","enabled":true,"conditions":[{"field":"score","operator":"GREATER_OR_EQUAL","value":700}],"outputs":{"decisao":"APROVADO"}},{"id":"r2","order":1,"priority":1,"description":"fallback","enabled":true,"conditions":[],"outputs":{"decisao":"NEGADO"}}],"defaultOutput":{"decisao":"NEGADO"}}
            ```
            """;
        when(llm.complete(anyString(), anyString())).thenReturn(new LlmCompletion(validTableJson, "gpt-test", 42L));

        AiAuthoringService service = new AiAuthoringService(engineRepo, kieRepo, dmnValidator, llm, auditRepo, mapper, 4, CLOCK);
        AiDraftSuggestion nativeDraft = service.generateNativeDraft("credito", "Aprovar CPF 111.222.333-44 com score >= 700", "alice");
        assertThat(nativeDraft.validationPassed()).as("issues: %s", nativeDraft.validationIssues()).isTrue();
        assertThat(nativeDraft.redactedPiiCount()).isEqualTo(1);
        assertThat(nativeDraft.promptSanitized()).contains("[REDACTED_CPF]");

        ArgumentCaptor<String> userPromptCaptor = ArgumentCaptor.forClass(String.class);
        verify(llm).complete(anyString(), userPromptCaptor.capture());
        assertThat(userPromptCaptor.getValue()).doesNotContain("111.222.333-44");

        when(llm.complete(anyString(), anyString())).thenReturn(new LlmCompletion("<definitions/>", "gpt-test", 15L));
        when(dmnValidator.validateAndExtractSummary("<definitions/>")).thenReturn(new KieDmnModelSummary("ns", "name", List.of(), List.of()));
        AiDraftSuggestion kieDraft = service.generateKieDmnDraft("credito-dmn", "Gere DMN", "alice");
        assertThat(kieDraft.validationPassed()).isTrue();

        when(llm.complete(anyString(), anyString())).thenReturn(new LlmCompletion("[{\"name\":\"c1\",\"description\":\"d\",\"input\":{\"score\":750},\"expectedOutput\":{\"decisao\":\"APROVADO\"}}]", "gpt-test", 10L));
        AiScenarioSuggestion scenarios = service.generateScenarios("NATIVE", "credito", "Gere cenarios", 3, "alice");
        assertThat(scenarios.scenarios()).hasSize(1);

        when(llm.complete(anyString(), anyString())).thenReturn(new LlmCompletion("invalid-json", "gpt-test", 10L));
        assertThat(service.generateNativeDraft("credito", "bad", "alice").validationPassed()).isFalse();

        assertThatThrownBy(() -> service.generateNativeDraft("credito", "limit", "alice"))
            .isInstanceOf(AiRateLimitExceededException.class);

        when(auditRepo.findByTenant("default", "credito", 0, 10)).thenReturn(List.of());
        assertThat(service.listAudit("credito", 0, 10)).isEmpty();

        // Separate instance with higher limit to cover missing engines, code fences, truncation, scenarios KIE/invalid, null actor
        AiAuthoringService highLimit = new AiAuthoringService(engineRepo, kieRepo, dmnValidator, llm, auditRepo, mapper, 20, CLOCK);
        when(engineRepo.findByEngineKey(new EngineKey("missing"))).thenReturn(Optional.empty());
        assertThatThrownBy(() -> highLimit.generateNativeDraft("missing", "p", "alice"))
            .isInstanceOf(EngineNotFoundException.class);
        assertThatThrownBy(() -> highLimit.generateScenarios("NATIVE", "missing", "p", 2, "alice"))
            .isInstanceOf(EngineNotFoundException.class);
        when(kieRepo.findByEngineKey(new EngineKey("missing-dmn"))).thenReturn(Optional.empty());
        assertThatThrownBy(() -> highLimit.generateKieDmnDraft("missing-dmn", "p", "alice"))
            .isInstanceOf(KieEngineNotFoundException.class);
        assertThatThrownBy(() -> highLimit.generateScenarios("APACHE_KIE_DMN", "missing-dmn", "p", 2, "alice"))
            .isInstanceOf(KieEngineNotFoundException.class);

        when(llm.complete(anyString(), anyString())).thenReturn(new LlmCompletion("```xml\n<definitions/>\n```", "gpt-test", 5L));
        when(dmnValidator.validateAndExtractSummary("<definitions/>")).thenThrow(new IllegalArgumentException("bad dmn"));
        assertThat(highLimit.generateKieDmnDraft("credito-dmn", "x".repeat(300), null).validationPassed()).isFalse();

        when(llm.complete(anyString(), anyString())).thenReturn(new LlmCompletion("[]", "gpt-test", 5L));
        assertThat(highLimit.generateScenarios("APACHE_KIE_DMN", "credito-dmn", "y".repeat(240), 2, "   ").scenarios()).isEmpty();

        when(llm.complete(anyString(), anyString())).thenReturn(new LlmCompletion("not-json", "gpt-test", 5L));
        assertThat(highLimit.generateScenarios("NATIVE", "credito", "p", 2, "alice").scenarios()).isEmpty();

        ArgumentCaptor<AiAuthoringAuditRecord> auditCaptor = ArgumentCaptor.forClass(AiAuthoringAuditRecord.class);
        verify(auditRepo, org.mockito.Mockito.atLeastOnce()).save(auditCaptor.capture());
        assertThat(auditCaptor.getAllValues())
            .anySatisfy(r -> assertThat(r.sanitizedPromptPreview()).hasSize(240));

        AiAuthoringAuditRecord savedAudit = auditCaptor.getAllValues().getFirst();
        when(auditRepo.findByTenant("default", "credito", 0, 10)).thenReturn(List.of(savedAudit));
        assertThat(highLimit.listAudit("credito", 0, 10)).containsExactly(savedAudit);
    }

    @Test
    void shouldExecuteCounterfactualForNativeAndKieDmn() {
        EngineRepositoryPort engineRepo = mock(EngineRepositoryPort.class);
        RuleDraftRepositoryPort draftRepo = mock(RuleDraftRepositoryPort.class);
        RuleSnapshotRepositoryPort snapRepo = mock(RuleSnapshotRepositoryPort.class);
        KieDmnDraftRepositoryPort kieDraftRepo = mock(KieDmnDraftRepositoryPort.class);
        KieDmnSnapshotRepositoryPort kieSnapRepo = mock(KieDmnSnapshotRepositoryPort.class);
        KieDmnEvaluatorPort kieEval = mock(KieDmnEvaluatorPort.class);

        EngineContract contract = new EngineContract(
            List.of(new InputFieldDefinition("score", FieldType.NUMBER, true, "score")),
            List.of(new OutputFieldDefinition("decisao", FieldType.STRING, "decisao"))
        );
        DecisionEngine engine = new DecisionEngine("e1", new EngineKey("credito"), "Credito", "desc", contract, null, 0L, CLOCK.instant(), CLOCK.instant());
        DecisionTableDefinition table = new DecisionTableDefinition(
            HitPolicy.FIRST,
            List.of(new DecisionRule("r1", 0, 0, "ok", true,
                List.of(new RuleCondition("score", ConditionOperator.GREATER_OR_EQUAL, BigDecimal.valueOf(700))),
                Map.of("decisao", "APROVADO"))),
            Map.of("decisao", "NEGADO")
        );
        RuleDraft draft = new RuleDraft("d1", new EngineKey("credito"), table, null, 0L, "alice", CLOCK.instant(), CLOCK.instant());

        when(engineRepo.findByEngineKey(new EngineKey("credito"))).thenReturn(Optional.of(engine));
        when(draftRepo.findByEngineKey(new EngineKey("credito"))).thenReturn(Optional.of(draft));

        CounterfactualService cfService = new CounterfactualService(engineRepo, draftRepo, snapRepo, kieDraftRepo, kieSnapRepo, kieEval);
        CounterfactualRequest req = new CounterfactualRequest(
            Map.of("score", 500),
            "decisao",
            "APROVADO",
            List.of(new MutableFieldConstraint("score", "NUMBER", BigDecimal.ZERO, BigDecimal.valueOf(1000), BigDecimal.TEN, null)),
            200,
            1
        );
        CounterfactualResult nativeRes = cfService.analyzeNative("credito", "DRAFT", null, req);
        assertThat(nativeRes.achieved()).isTrue();
        assertThat(new BigDecimal(nativeRes.changes().getFirst().suggestedValue().toString())).isEqualByComparingTo("700");

        KieDmnDraft kieDraft = new KieDmnDraft("kd1", new EngineKey("credito-dmn"), "<dmn/>", new KieDmnModelSummary("ns", "n", List.of(), List.of()), 6, null, 0L, "alice", CLOCK.instant(), CLOCK.instant());
        when(kieDraftRepo.findByEngineKey(new EngineKey("credito-dmn"))).thenReturn(Optional.of(kieDraft));
        when(kieEval.compile("<dmn/>")).thenReturn((input, names) -> {
            BigDecimal s = new BigDecimal(input.get("score").toString());
            String res = s.compareTo(BigDecimal.valueOf(650)) >= 0 ? "APROVADO" : "NEGADO";
            var dr = new com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnDecisionResult("d1", "decisao", "SUCCEEDED", res, List.of());
            return new KieDmnEvaluationResult("ns", "n", List.of(dr), Map.of("decisao", res), List.of(), false, 1L);
        });
        CounterfactualResult kieRes = cfService.analyzeKieDmn("credito-dmn", "DRAFT", null, req);
        assertThat(kieRes.achieved()).isTrue();
        assertThat(new BigDecimal(kieRes.changes().getFirst().suggestedValue().toString())).isEqualByComparingTo("650");

        // PUBLISHED mode (latest and explicit version) and not-found paths
        RuleSnapshot nativeSnap = new RuleSnapshot(
            "s1", new EngineKey("credito"), 2, contract, table,
            "a".repeat(64), "pub", mock(com.plataformadecisao.controlplane.publication.domain.model.PublicationDispatch.class),
            "alice", CLOCK.instant()
        );
        when(snapRepo.findByEngineKeyAndVersion(new EngineKey("credito"), 2)).thenReturn(Optional.of(nativeSnap));
        when(snapRepo.findLatestByEngineKey(new EngineKey("credito"))).thenReturn(Optional.of(nativeSnap));
        assertThat(cfService.analyzeNative("credito", "PUBLISHED", 2, req).achieved()).isTrue();
        assertThat(cfService.analyzeNative("credito", "PUBLISHED", null, req).achieved()).isTrue();

        when(snapRepo.findByEngineKeyAndVersion(new EngineKey("credito"), 99)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> cfService.analyzeNative("credito", "PUBLISHED", 99, req))
            .isInstanceOf(PublishedSnapshotNotFoundException.class);
        when(engineRepo.findByEngineKey(new EngineKey("missing"))).thenReturn(Optional.empty());
        assertThatThrownBy(() -> cfService.analyzeNative("missing", "DRAFT", null, req))
            .isInstanceOf(EngineNotFoundException.class);
        when(engineRepo.findByEngineKey(new EngineKey("no-draft"))).thenReturn(Optional.of(engine));
        when(draftRepo.findByEngineKey(new EngineKey("no-draft"))).thenReturn(Optional.empty());
        assertThatThrownBy(() -> cfService.analyzeNative("no-draft", "DRAFT", null, req))
            .isInstanceOf(RuleDraftNotFoundException.class);

        KieDmnSnapshot kieSnap = new KieDmnSnapshot(
            "ks1", new EngineKey("credito-dmn"), 1, "<dmn/>",
            new KieDmnModelSummary("ns", "n", List.of(), List.of()), 6,
            "b".repeat(64), "pub", mock(com.plataformadecisao.controlplane.kiedmn.domain.model.KiePublicationDispatch.class),
            "alice", CLOCK.instant()
        );
        when(kieSnapRepo.findByEngineKeyAndVersion(new EngineKey("credito-dmn"), 1)).thenReturn(Optional.of(kieSnap));
        when(kieSnapRepo.findLatestByEngineKey(new EngineKey("credito-dmn"))).thenReturn(Optional.of(kieSnap));
        assertThat(cfService.analyzeKieDmn("credito-dmn", "PUBLISHED", 1, req).achieved()).isTrue();
        assertThat(cfService.analyzeKieDmn("credito-dmn", "PUBLISHED", null, req).achieved()).isTrue();

        when(kieSnapRepo.findByEngineKeyAndVersion(new EngineKey("credito-dmn"), 99)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> cfService.analyzeKieDmn("credito-dmn", "PUBLISHED", 99, req))
            .isInstanceOf(KieDmnPublishedSnapshotNotFoundException.class);
        when(kieDraftRepo.findByEngineKey(new EngineKey("missing-dmn"))).thenReturn(Optional.empty());
        assertThatThrownBy(() -> cfService.analyzeKieDmn("missing-dmn", "DRAFT", null, req))
            .isInstanceOf(KieDmnDraftNotFoundException.class);
    }
}
