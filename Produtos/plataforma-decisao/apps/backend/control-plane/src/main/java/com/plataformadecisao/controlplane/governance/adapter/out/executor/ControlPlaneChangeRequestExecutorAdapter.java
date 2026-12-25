package com.plataformadecisao.controlplane.governance.adapter.out.executor;

import com.plataformadecisao.controlplane.engine.domain.model.DecisionEngine;
import com.plataformadecisao.controlplane.engine.domain.port.out.EngineRepositoryPort;
import com.plataformadecisao.controlplane.experiment.application.service.ExperimentManagementService;
import com.plataformadecisao.controlplane.experiment.application.service.ExperimentManagementService.CreateExperimentCommand;
import com.plataformadecisao.controlplane.experiment.domain.model.Experiment;
import com.plataformadecisao.controlplane.governance.domain.model.ActorPrincipal;
import com.plataformadecisao.controlplane.governance.domain.model.ChangeRequest;
import com.plataformadecisao.controlplane.governance.domain.port.out.ChangeRequestExecutorPort;
import com.plataformadecisao.controlplane.kiedmn.application.service.RollbackKieDmnVersionService;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnDraft;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieEngine;
import com.plataformadecisao.controlplane.kiedmn.domain.model.PublishKieDmnCommand;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.PublishKieDmnVersionUseCase;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnDraftRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieEngineRepositoryPort;
import com.plataformadecisao.controlplane.promotion.application.service.PromotionBundleService;
import com.plataformadecisao.controlplane.publication.application.service.RollbackRuleVersionService;
import com.plataformadecisao.controlplane.publication.domain.model.PublishRuleCommand;
import com.plataformadecisao.controlplane.publication.domain.port.in.PublishRuleVersionUseCase;
import com.plataformadecisao.controlplane.ruleset.domain.model.RuleDraft;
import com.plataformadecisao.controlplane.ruleset.domain.port.out.RuleDraftRepositoryPort;
import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.experiment.ExperimentMode;
import com.plataformadecisao.core.experiment.ExperimentStatus;
import com.plataformadecisao.core.publication.DmnSnapshotChecksum;
import com.plataformadecisao.core.publication.RuleSnapshotChecksum;
import java.util.Map;
import java.util.Objects;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * Executa publicações, rollbacks e experimentos aprovados no fluxo 4-olhos e valida frescor (staleness) (US-021, US-022, RN-022, RN-023).
 */
@Component
public class ControlPlaneChangeRequestExecutorAdapter implements ChangeRequestExecutorPort {

    private final EngineRepositoryPort engineRepository;
    private final RuleDraftRepositoryPort draftRepository;
    private final KieEngineRepositoryPort kieEngineRepository;
    private final KieDmnDraftRepositoryPort kieDraftRepository;
    private final PublishRuleVersionUseCase publishRuleUseCase;
    private final PublishKieDmnVersionUseCase publishKieUseCase;
    private final RollbackRuleVersionService rollbackRuleService;
    private final RollbackKieDmnVersionService rollbackKieService;
    private final ObjectProvider<ExperimentManagementService> experimentServiceProvider;
    private final ObjectProvider<PromotionBundleService> promotionServiceProvider;

    public ControlPlaneChangeRequestExecutorAdapter(
        EngineRepositoryPort engineRepository,
        RuleDraftRepositoryPort draftRepository,
        KieEngineRepositoryPort kieEngineRepository,
        KieDmnDraftRepositoryPort kieDraftRepository,
        PublishRuleVersionUseCase publishRuleUseCase,
        PublishKieDmnVersionUseCase publishKieUseCase,
        RollbackRuleVersionService rollbackRuleService,
        RollbackKieDmnVersionService rollbackKieService,
        ObjectProvider<ExperimentManagementService> experimentServiceProvider,
        ObjectProvider<PromotionBundleService> promotionServiceProvider
    ) {
        this.engineRepository = engineRepository;
        this.draftRepository = draftRepository;
        this.kieEngineRepository = kieEngineRepository;
        this.kieDraftRepository = kieDraftRepository;
        this.publishRuleUseCase = publishRuleUseCase;
        this.publishKieUseCase = publishKieUseCase;
        this.rollbackRuleService = rollbackRuleService;
        this.rollbackKieService = rollbackKieService;
        this.experimentServiceProvider = experimentServiceProvider;
        this.promotionServiceProvider = promotionServiceProvider;
    }

    @Override
    public boolean isStillFresh(ChangeRequest request) {
        EngineKey key = new EngineKey(request.engineKey());
        return switch (request.type()) {
            case PUBLISH_NATIVE -> {
                DecisionEngine engine = engineRepository.findByEngineKey(key).orElse(null);
                RuleDraft draft = draftRepository.findByEngineKey(key).orElse(null);
                if (engine == null || draft == null) {
                    yield false;
                }
                String checksum = RuleSnapshotChecksum.computeSha256(engine.contract(), draft.ruleDefinition());
                yield Objects.equals(draft.version(), request.targetDraftVersion())
                    && Objects.equals(checksum, request.targetChecksumSha256());
            }
            case PUBLISH_KIE_DMN -> {
                KieDmnDraft draft = kieDraftRepository.findByEngineKey(key).orElse(null);
                if (draft == null) {
                    yield false;
                }
                String checksum = DmnSnapshotChecksum.computeSha256(draft.dmnXml());
                yield Objects.equals(draft.version(), request.targetDraftVersion())
                    && Objects.equals(checksum, request.targetChecksumSha256());
            }
            case ROLLBACK_NATIVE -> engineRepository.findByEngineKey(key)
                .map(e -> Objects.equals(
                    e.latestPublishedVersion() == null ? null : e.latestPublishedVersion().longValue(),
                    request.targetDraftVersion()
                ))
                .orElse(false);
            case ROLLBACK_KIE_DMN -> kieEngineRepository.findByEngineKey(key)
                .map(KieEngine::latestPublishedVersion)
                .map(v -> Objects.equals(v.longValue(), request.targetDraftVersion()))
                .orElse(false);
            case ACTIVATE_EXPERIMENT -> {
                ExperimentManagementService expSvc = experimentServiceProvider.getIfAvailable();
                yield expSvc != null && !expSvc.hasActiveExperiment(request.engineType(), request.engineKey());
            }
            case PROMOTE_EXPERIMENT -> {
                ExperimentManagementService expSvc = experimentServiceProvider.getIfAvailable();
                String expId = request.payloadSnapshot() == null ? null : String.valueOf(request.payloadSnapshot().get("experimentId"));
                if (expSvc == null || expId == null || expId.isBlank()) {
                    yield false;
                }
                Experiment exp = expSvc.requireByEngine(request.engineType(), request.engineKey(), expId);
                yield exp.status() == ExperimentStatus.ACTIVE;
            }
            case PROMOTE_BUNDLE -> promotionServiceProvider.getIfAvailable() != null
                && request.targetChecksumSha256() != null
                && !request.targetChecksumSha256().isBlank();
        };
    }

    @Override
    public Integer executeApproved(ChangeRequest request, ActorPrincipal approver, String correlationId) {
        String idempotencyKey = "cr-" + request.id();
        String releaseNotes = request.reason();
        return switch (request.type()) {
            case PUBLISH_NATIVE -> publishRuleUseCase.publish(new PublishRuleCommand(
                request.engineKey(),
                request.targetDraftVersion(),
                releaseNotes,
                idempotencyKey,
                request.requesterId(),
                correlationId,
                approver.actorId()
            )).snapshot().versionNumber();
            case PUBLISH_KIE_DMN -> publishKieUseCase.publish(new PublishKieDmnCommand(
                request.engineKey(),
                request.targetDraftVersion(),
                releaseNotes,
                idempotencyKey,
                request.requesterId(),
                correlationId,
                approver.actorId()
            )).snapshot().versionNumber();
            case ROLLBACK_NATIVE -> rollbackRuleService.rollback(
                request.engineKey(),
                request.targetRollbackVersion(),
                request.reason(),
                request.targetDraftVersion() == null ? null : request.targetDraftVersion().intValue(),
                idempotencyKey,
                request.requesterId(),
                approver.actorId(),
                correlationId
            ).snapshot().versionNumber();
            case ROLLBACK_KIE_DMN -> rollbackKieService.rollback(
                request.engineKey(),
                request.targetRollbackVersion(),
                request.reason(),
                request.targetDraftVersion() == null ? null : request.targetDraftVersion().intValue(),
                idempotencyKey,
                request.requesterId(),
                approver.actorId(),
                correlationId
            ).snapshot().versionNumber();
            case ACTIVATE_EXPERIMENT -> {
                ExperimentManagementService expSvc = experimentServiceProvider.getObject();
                Map<String, Object> p = request.payloadSnapshot();
                Experiment created = expSvc.create(
                    new CreateExperimentCommand(
                        request.engineType(),
                        request.engineKey(),
                        ExperimentMode.valueOf(String.valueOf(p.get("mode"))),
                        ((Number) p.get("championVersion")).intValue(),
                        ((Number) p.get("challengerVersion")).intValue(),
                        p.get("challengerPercentage") instanceof Number n ? n.intValue() : 0,
                        p.get("routingKeyField") instanceof String s ? s : null
                    ),
                    request.requesterId(),
                    approver.actorId(),
                    correlationId
                );
                yield created.challengerVersion();
            }
            case PROMOTE_EXPERIMENT -> {
                ExperimentManagementService expSvc = experimentServiceProvider.getObject();
                Map<String, Object> p = request.payloadSnapshot();
                Experiment promoted = expSvc.promote(
                    request.engineType(),
                    request.engineKey(),
                    String.valueOf(p.get("experimentId")),
                    p.get("reason") instanceof String s ? s : request.reason(),
                    request.requesterId(),
                    approver.actorId(),
                    correlationId
                );
                yield promoted.promotedVersionNumber();
            }
            case PROMOTE_BUNDLE -> promotionServiceProvider.getObject().executeApprovedBundlePromotion(request, approver, correlationId);
        };
    }
}
