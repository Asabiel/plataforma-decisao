package com.plataformadecisao.controlplane.governance.adapter.in.web;

import com.plataformadecisao.controlplane.analysis.application.service.StaticAnalysisService;
import com.plataformadecisao.controlplane.engine.domain.exception.EngineNotFoundException;
import com.plataformadecisao.controlplane.engine.domain.model.DecisionEngine;
import com.plataformadecisao.controlplane.engine.domain.port.out.EngineRepositoryPort;
import com.plataformadecisao.controlplane.governance.application.service.ChangeRequestManagementService;
import com.plataformadecisao.controlplane.governance.domain.model.ActorPrincipal;
import com.plataformadecisao.controlplane.governance.domain.model.ChangeRequest;
import com.plataformadecisao.controlplane.governance.domain.model.ChangeRequestType;
import com.plataformadecisao.controlplane.governance.domain.port.out.CurrentActorPort;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnDraftNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieEngineNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnDraft;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieEngine;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnDraftRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieEngineRepositoryPort;
import com.plataformadecisao.controlplane.regression.application.service.TestScenarioManagementService;
import com.plataformadecisao.controlplane.regression.application.service.TestSuiteExecutionService;
import com.plataformadecisao.controlplane.ruleset.domain.exception.RuleDraftNotFoundException;
import com.plataformadecisao.controlplane.ruleset.domain.model.RuleDraft;
import com.plataformadecisao.controlplane.ruleset.domain.port.out.RuleDraftRepositoryPort;
import com.plataformadecisao.core.analysis.StaticAnalysisReport;
import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.publication.DmnSnapshotChecksum;
import com.plataformadecisao.core.publication.RuleSnapshotChecksum;
import com.plataformadecisao.core.rule.DecisionTableDefinition;
import com.plataformadecisao.core.rule.RuleContractValidator;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Aplica gates de análise estática (RN-020), suíte de regressão (RN-021) e 4-olhos (RN-022)
 * antes de publicações diretas em {@code RulePublicationController} e {@code KieDmnPublicationController}.
 */
@Component
public class PublishGovernanceGuard {

    private final EngineRepositoryPort engineRepository;
    private final RuleDraftRepositoryPort draftRepository;
    private final KieEngineRepositoryPort kieEngineRepository;
    private final KieDmnDraftRepositoryPort kieDraftRepository;
    private final StaticAnalysisService staticAnalysisService;
    private final TestSuiteExecutionService regressionService;
    private final ChangeRequestManagementService changeRequestService;
    private final CurrentActorPort currentActorPort;

    public PublishGovernanceGuard(
        EngineRepositoryPort engineRepository,
        RuleDraftRepositoryPort draftRepository,
        KieEngineRepositoryPort kieEngineRepository,
        KieDmnDraftRepositoryPort kieDraftRepository,
        StaticAnalysisService staticAnalysisService,
        TestSuiteExecutionService regressionService,
        ChangeRequestManagementService changeRequestService,
        CurrentActorPort currentActorPort
    ) {
        this.engineRepository = engineRepository;
        this.draftRepository = draftRepository;
        this.kieEngineRepository = kieEngineRepository;
        this.kieDraftRepository = kieDraftRepository;
        this.staticAnalysisService = staticAnalysisService;
        this.regressionService = regressionService;
        this.changeRequestService = changeRequestService;
        this.currentActorPort = currentActorPort;
    }

    public Optional<ChangeRequest> checkNativePublish(
        String engineKey, Long expectedDraftVersion, String releaseNotes, String actorHeader
    ) {
        EngineKey key = new EngineKey(engineKey);
        DecisionEngine engine = engineRepository.findByEngineKey(key)
            .orElseThrow(() -> new EngineNotFoundException(key.value()));
        RuleDraft draft = draftRepository.findByEngineKey(key)
            .orElseThrow(() -> new RuleDraftNotFoundException(key.value()));
        DecisionTableDefinition validated = RuleContractValidator.validateAndNormalize(draft.ruleDefinition(), engine.contract());
        String checksum = RuleSnapshotChecksum.computeSha256(engine.contract(), validated);

        StaticAnalysisReport analysis = staticAnalysisService.analyzeAndEnforceNative(
            engine, validated, draft.version() == null ? null : draft.version().intValue()
        );
        String regressionRunId = regressionService.enforceGateOrReturnRunId(
            TestScenarioManagementService.ENGINE_TYPE_NATIVE,
            key.value(),
            engine.policies().regressionGatePolicy().enabled(),
            checksum
        );

        if (engine.policies().governancePolicy().fourEyesRequired()) {
            ActorPrincipal actor = currentActorPort.resolveCurrentActor(actorHeader);
            return Optional.of(changeRequestService.createPending(
                TestScenarioManagementService.ENGINE_TYPE_NATIVE,
                key.value(),
                ChangeRequestType.PUBLISH_NATIVE,
                actor,
                expectedDraftVersion != null ? expectedDraftVersion : draft.version(),
                checksum,
                null,
                Map.of("releaseNotes", releaseNotes == null ? "" : releaseNotes),
                analysis.toSummary(),
                regressionRunId,
                releaseNotes
            ));
        }
        return Optional.empty();
    }

    public Optional<ChangeRequest> checkKiePublish(
        String engineKey, Long expectedDraftVersion, String releaseNotes, String actorHeader
    ) {
        EngineKey key = new EngineKey(engineKey);
        KieEngine engine = kieEngineRepository.findByEngineKey(key)
            .orElseThrow(() -> new KieEngineNotFoundException(key.value()));
        KieDmnDraft draft = kieDraftRepository.findByEngineKey(key)
            .orElseThrow(() -> new KieDmnDraftNotFoundException(key.value()));
        String checksum = DmnSnapshotChecksum.computeSha256(draft.dmnXml());

        StaticAnalysisReport analysis = staticAnalysisService.analyzeAndEnforceKie(
            key.value(),
            engine.policies().staticAnalysisPolicy().blockOnErrors(),
            draft.dmnXml(),
            draft.version() == null ? null : draft.version().intValue()
        );
        String regressionRunId = regressionService.enforceGateOrReturnRunId(
            TestScenarioManagementService.ENGINE_TYPE_KIE,
            key.value(),
            engine.policies().regressionGatePolicy().enabled(),
            checksum
        );

        if (engine.policies().governancePolicy().fourEyesRequired()) {
            ActorPrincipal actor = currentActorPort.resolveCurrentActor(actorHeader);
            return Optional.of(changeRequestService.createPending(
                TestScenarioManagementService.ENGINE_TYPE_KIE,
                key.value(),
                ChangeRequestType.PUBLISH_KIE_DMN,
                actor,
                expectedDraftVersion != null ? expectedDraftVersion : draft.version(),
                checksum,
                null,
                Map.of("releaseNotes", releaseNotes == null ? "" : releaseNotes),
                analysis.toSummary(),
                regressionRunId,
                releaseNotes
            ));
        }
        return Optional.empty();
    }
}
