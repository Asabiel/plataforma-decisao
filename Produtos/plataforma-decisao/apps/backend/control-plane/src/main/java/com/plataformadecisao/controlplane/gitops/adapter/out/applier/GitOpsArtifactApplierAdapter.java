package com.plataformadecisao.controlplane.gitops.adapter.out.applier;

import com.plataformadecisao.controlplane.gitops.domain.model.GitOpsModels.GitOpsFileChange;
import com.plataformadecisao.controlplane.gitops.domain.port.out.GitOpsPorts.ApplyResult;
import com.plataformadecisao.controlplane.gitops.domain.port.out.GitOpsPorts.GitOpsArtifactApplierPort;
import com.plataformadecisao.controlplane.governance.application.service.ChangeRequestManagementService;
import com.plataformadecisao.controlplane.governance.domain.model.ActorPrincipal;
import com.plataformadecisao.controlplane.governance.domain.model.ChangeRequestType;
import com.plataformadecisao.controlplane.governance.domain.model.PlatformRole;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnDraft;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.SaveKieDmnDraftUseCase;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.SaveKieDmnDraftUseCase.SaveKieDmnDraftCommand;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnDraftRepositoryPort;
import com.plataformadecisao.controlplane.ruleset.domain.model.RuleDraft;
import com.plataformadecisao.controlplane.ruleset.domain.port.in.SaveRuleDraftUseCase;
import com.plataformadecisao.controlplane.ruleset.domain.port.in.SaveRuleDraftUseCase.SaveRuleDraftCommand;
import com.plataformadecisao.controlplane.ruleset.domain.port.out.RuleDraftRepositoryPort;
import com.plataformadecisao.controlplane.tenant.application.service.TenantContextHolder;
import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.publication.DmnSnapshotChecksum;
import com.plataformadecisao.core.rule.DecisionTableDefinition;
import com.plataformadecisao.core.tenant.TenantId;
import java.util.EnumSet;
import java.util.Map;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
public class GitOpsArtifactApplierAdapter implements GitOpsArtifactApplierPort {

    private final RuleDraftRepositoryPort draftRepo;
    private final SaveRuleDraftUseCase saveDraftUseCase;
    private final KieDmnDraftRepositoryPort kieDraftRepo;
    private final SaveKieDmnDraftUseCase saveKieDraftUseCase;
    private final ObjectProvider<ChangeRequestManagementService> crServiceProvider;
    private final JsonMapper jsonMapper;

    public GitOpsArtifactApplierAdapter(
        RuleDraftRepositoryPort draftRepo,
        SaveRuleDraftUseCase saveDraftUseCase,
        KieDmnDraftRepositoryPort kieDraftRepo,
        SaveKieDmnDraftUseCase saveKieDraftUseCase,
        ObjectProvider<ChangeRequestManagementService> crServiceProvider,
        JsonMapper jsonMapper
    ) {
        this.draftRepo = draftRepo;
        this.saveDraftUseCase = saveDraftUseCase;
        this.kieDraftRepo = kieDraftRepo;
        this.saveKieDraftUseCase = saveKieDraftUseCase;
        this.crServiceProvider = crServiceProvider;
        this.jsonMapper = jsonMapper;
    }

    @Override
    public ApplyResult applyAsDraft(String tenantId, GitOpsFileChange file, boolean autoCreateCr, String actorId, String commitSha) {
        String path = file.path().replace('\\', '/');
        String filename = path.substring(path.lastIndexOf('/') + 1);
        TenantId prev = TenantContextHolder.current();
        TenantContextHolder.set(new TenantId(tenantId));
        try {
            if (path.endsWith(".dmn")) {
                String engineKey = filename.substring(0, filename.length() - 4);
                EngineKey key = new EngineKey(engineKey);
                Long expectedVersion = kieDraftRepo.findByEngineKey(key).map(KieDmnDraft::version).orElse(null);
                KieDmnDraft saved = saveKieDraftUseCase.save(new SaveKieDmnDraftCommand(
                    key, file.content(), expectedVersion, actorId
                ));
                String crId = null;
                if (autoCreateCr && crServiceProvider.getIfAvailable() != null) {
                    crId = crServiceProvider.getObject().createPending(
                        "APACHE_KIE_DMN",
                        engineKey,
                        ChangeRequestType.PUBLISH_KIE_DMN,
                        new ActorPrincipal(actorId, actorId, EnumSet.of(PlatformRole.AUTHOR)),
                        saved.version(),
                        DmnSnapshotChecksum.computeSha256(saved.dmnXml()),
                        null,
                        Map.of("commitSha", commitSha, "path", path),
                        null,
                        null,
                        "GitOps sync commit " + commitSha
                    ).id();
                }
                return new ApplyResult(true, crId);
            }
            if (path.endsWith(".json")) {
                String engineKey = filename.substring(0, filename.length() - 5);
                EngineKey key = new EngineKey(engineKey);
                DecisionTableDefinition def = jsonMapper.readValue(file.content(), DecisionTableDefinition.class);
                Long expectedVersion = draftRepo.findByEngineKey(key).map(RuleDraft::version).orElse(null);
                RuleDraft saved = saveDraftUseCase.save(new SaveRuleDraftCommand(engineKey, def, expectedVersion, actorId));
                String crId = null;
                if (autoCreateCr && crServiceProvider.getIfAvailable() != null) {
                    crId = crServiceProvider.getObject().createPending(
                        "NATIVE",
                        engineKey,
                        ChangeRequestType.PUBLISH_NATIVE,
                        new ActorPrincipal(actorId, actorId, EnumSet.of(PlatformRole.AUTHOR)),
                        saved.version(),
                        commitSha,
                        null,
                        Map.of("commitSha", commitSha, "path", path),
                        null,
                        null,
                        "GitOps sync commit " + commitSha
                    ).id();
                }
                return new ApplyResult(true, crId);
            }
            return new ApplyResult(false, null);
        } finally {
            TenantContextHolder.set(prev);
        }
    }
}
