package com.plataformadecisao.controlplane.ai.adapter.in.web;

import com.plataformadecisao.controlplane.ai.application.service.AiAuthoringService;
import com.plataformadecisao.controlplane.ai.application.service.CounterfactualService;
import com.plataformadecisao.controlplane.ai.domain.model.AiModels.AiAuthoringAuditRecord;
import com.plataformadecisao.controlplane.ai.domain.model.AiModels.AiDraftSuggestion;
import com.plataformadecisao.controlplane.ai.domain.model.AiModels.AiScenarioSuggestion;
import com.plataformadecisao.controlplane.governance.domain.port.out.CurrentActorPort;
import com.plataformadecisao.core.explainability.CounterfactualRequest;
import com.plataformadecisao.core.explainability.CounterfactualResult;
import com.plataformadecisao.core.explainability.MutableFieldConstraint;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class AiAssistantController {

    private final AiAuthoringService authoringService;
    private final CounterfactualService counterfactualService;
    private final CurrentActorPort currentActorPort;

    public AiAssistantController(
        AiAuthoringService authoringService,
        CounterfactualService counterfactualService,
        CurrentActorPort currentActorPort
    ) {
        this.authoringService = authoringService;
        this.counterfactualService = counterfactualService;
        this.currentActorPort = currentActorPort;
    }

    public record GenerateDraftRequest(@NotBlank String prompt) {
    }

    public record GenerateScenariosRequest(@NotBlank String prompt, Integer count) {
    }

    public record CounterfactualHttpRequest(
        String target,
        Integer versionNumber,
        Map<String, Object> input,
        @NotBlank String targetOutputField,
        Object desiredOutputValue,
        @NotEmpty List<MutableFieldConstraint> mutableFields,
        Integer maxIterations,
        Integer maxFieldsToChange
    ) {
        CounterfactualRequest toCore() {
            return new CounterfactualRequest(
                input == null ? Map.of() : input,
                targetOutputField,
                desiredOutputValue,
                mutableFields,
                maxIterations == null ? CounterfactualRequest.DEFAULT_MAX_ITERATIONS : maxIterations,
                maxFieldsToChange == null ? CounterfactualRequest.DEFAULT_MAX_FIELDS : maxFieldsToChange
            );
        }
    }

    @PostMapping("/engines/{engineKey}/ai/generate-draft")
    AiDraftSuggestion generateNativeDraft(
        @PathVariable String engineKey,
        @Valid @RequestBody GenerateDraftRequest req,
        @RequestHeader(value = "X-Actor-Id", required = false) String actorHeader
    ) {
        return authoringService.generateNativeDraft(engineKey, req.prompt(), currentActorPort.resolveCurrentActor(actorHeader).actorId());
    }

    @PostMapping("/kie-engines/{engineKey}/ai/generate-draft")
    AiDraftSuggestion generateKieDraft(
        @PathVariable String engineKey,
        @Valid @RequestBody GenerateDraftRequest req,
        @RequestHeader(value = "X-Actor-Id", required = false) String actorHeader
    ) {
        return authoringService.generateKieDmnDraft(engineKey, req.prompt(), currentActorPort.resolveCurrentActor(actorHeader).actorId());
    }

    @PostMapping("/engines/{engineKey}/ai/generate-scenarios")
    AiScenarioSuggestion generateNativeScenarios(
        @PathVariable String engineKey,
        @Valid @RequestBody GenerateScenariosRequest req,
        @RequestHeader(value = "X-Actor-Id", required = false) String actorHeader
    ) {
        return authoringService.generateScenarios(
            "NATIVE", engineKey, req.prompt(), req.count() == null ? 5 : req.count(),
            currentActorPort.resolveCurrentActor(actorHeader).actorId()
        );
    }

    @PostMapping("/kie-engines/{engineKey}/ai/generate-scenarios")
    AiScenarioSuggestion generateKieScenarios(
        @PathVariable String engineKey,
        @Valid @RequestBody GenerateScenariosRequest req,
        @RequestHeader(value = "X-Actor-Id", required = false) String actorHeader
    ) {
        return authoringService.generateScenarios(
            "APACHE_KIE_DMN", engineKey, req.prompt(), req.count() == null ? 5 : req.count(),
            currentActorPort.resolveCurrentActor(actorHeader).actorId()
        );
    }

    @PostMapping("/engines/{engineKey}/sandbox/counterfactual")
    CounterfactualResult nativeCounterfactual(
        @PathVariable String engineKey,
        @Valid @RequestBody CounterfactualHttpRequest req
    ) {
        return counterfactualService.analyzeNative(engineKey, req.target(), req.versionNumber(), req.toCore());
    }

    @PostMapping("/kie-engines/{engineKey}/sandbox/counterfactual")
    CounterfactualResult kieCounterfactual(
        @PathVariable String engineKey,
        @Valid @RequestBody CounterfactualHttpRequest req
    ) {
        return counterfactualService.analyzeKieDmn(engineKey, req.target(), req.versionNumber(), req.toCore());
    }

    @GetMapping("/ai/audit")
    List<AiAuthoringAuditRecord> listAudit(
        @RequestParam(required = false) String engineKey,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        return authoringService.listAudit(engineKey, page, size);
    }
}
