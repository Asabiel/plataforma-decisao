package com.plataformadecisao.controlplane.promotion.adapter.out.gateway;

import com.plataformadecisao.controlplane.connector.domain.port.ConnectorRepositoryPort;
import com.plataformadecisao.controlplane.engine.domain.exception.EngineNotFoundException;
import com.plataformadecisao.controlplane.engine.domain.model.DecisionEngine;
import com.plataformadecisao.controlplane.engine.domain.port.in.CreateEngineUseCase;
import com.plataformadecisao.controlplane.engine.domain.port.in.CreateEngineUseCase.CreateEngineCommand;
import com.plataformadecisao.controlplane.engine.domain.port.out.EngineRepositoryPort;
import com.plataformadecisao.controlplane.governance.application.service.ChangeRequestManagementService;
import com.plataformadecisao.controlplane.governance.domain.model.ActorPrincipal;
import com.plataformadecisao.controlplane.governance.domain.model.ChangeRequest;
import com.plataformadecisao.controlplane.governance.domain.model.ChangeRequestType;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnPublishedSnapshotNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnDraft;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnSnapshot;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieEngine;
import com.plataformadecisao.controlplane.kiedmn.domain.model.PublishKieDmnCommand;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.CreateKieEngineUseCase;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.CreateKieEngineUseCase.CreateKieEngineCommand;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.PublishKieDmnVersionUseCase;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.SaveKieDmnDraftUseCase;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.SaveKieDmnDraftUseCase.SaveKieDmnDraftCommand;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnDraftRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieDmnSnapshotRepositoryPort;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieEngineRepositoryPort;
import com.plataformadecisao.controlplane.mlregistry.domain.port.out.MlRegistryPorts.EngineMlBindingRepositoryPort;
import com.plataformadecisao.controlplane.mlregistry.domain.port.out.MlRegistryPorts.MlModelVersionRepositoryPort;
import com.plataformadecisao.controlplane.promotion.domain.port.out.PromotionPorts.ExportableSnapshot;
import com.plataformadecisao.controlplane.promotion.domain.port.out.PromotionPorts.PromotionEngineGatewayPort;
import com.plataformadecisao.controlplane.sandbox.domain.exception.PublishedSnapshotNotFoundException;
import com.plataformadecisao.controlplane.publication.domain.model.PublishRuleCommand;
import com.plataformadecisao.controlplane.publication.domain.model.RuleSnapshot;
import com.plataformadecisao.controlplane.publication.domain.port.in.PublishRuleVersionUseCase;
import com.plataformadecisao.controlplane.publication.domain.port.out.RuleSnapshotRepositoryPort;
import com.plataformadecisao.controlplane.ruleset.domain.model.RuleDraft;
import com.plataformadecisao.controlplane.ruleset.domain.port.in.SaveRuleDraftUseCase;
import com.plataformadecisao.controlplane.ruleset.domain.port.in.SaveRuleDraftUseCase.SaveRuleDraftCommand;
import com.plataformadecisao.controlplane.ruleset.domain.port.out.RuleDraftRepositoryPort;
import com.plataformadecisao.controlplane.tenant.application.service.TenantContextHolder;
import com.plataformadecisao.core.engine.EngineContract;
import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.enrichment.ConnectorBinding;
import com.plataformadecisao.core.ml.MlModelBinding;
import com.plataformadecisao.core.rule.DecisionTableDefinition;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
public class PromotionEngineGatewayAdapter implements PromotionEngineGatewayPort {

    private final EngineRepositoryPort engineRepo;
    private final CreateEngineUseCase createEngineUseCase;
    private final RuleDraftRepositoryPort draftRepo;
    private final SaveRuleDraftUseCase saveDraftUseCase;
    private final RuleSnapshotRepositoryPort snapshotRepo;
    private final PublishRuleVersionUseCase publishRuleUseCase;
    private final KieEngineRepositoryPort kieEngineRepo;
    private final CreateKieEngineUseCase createKieEngineUseCase;
    private final KieDmnDraftRepositoryPort kieDraftRepo;
    private final SaveKieDmnDraftUseCase saveKieDraftUseCase;
    private final KieDmnSnapshotRepositoryPort kieSnapshotRepo;
    private final PublishKieDmnVersionUseCase publishKieUseCase;
    private final ConnectorRepositoryPort connectorRepo;
    private final EngineMlBindingRepositoryPort mlBindingRepo;
    private final MlModelVersionRepositoryPort mlVersionRepo;
    private final ObjectProvider<ChangeRequestManagementService> changeRequestServiceProvider;
    private final JsonMapper jsonMapper;

    public PromotionEngineGatewayAdapter(
        EngineRepositoryPort engineRepo,
        CreateEngineUseCase createEngineUseCase,
        RuleDraftRepositoryPort draftRepo,
        SaveRuleDraftUseCase saveDraftUseCase,
        RuleSnapshotRepositoryPort snapshotRepo,
        PublishRuleVersionUseCase publishRuleUseCase,
        KieEngineRepositoryPort kieEngineRepo,
        CreateKieEngineUseCase createKieEngineUseCase,
        KieDmnDraftRepositoryPort kieDraftRepo,
        SaveKieDmnDraftUseCase saveKieDraftUseCase,
        KieDmnSnapshotRepositoryPort kieSnapshotRepo,
        PublishKieDmnVersionUseCase publishKieUseCase,
        ConnectorRepositoryPort connectorRepo,
        EngineMlBindingRepositoryPort mlBindingRepo,
        MlModelVersionRepositoryPort mlVersionRepo,
        ObjectProvider<ChangeRequestManagementService> changeRequestServiceProvider,
        JsonMapper jsonMapper
    ) {
        this.engineRepo = engineRepo;
        this.createEngineUseCase = createEngineUseCase;
        this.draftRepo = draftRepo;
        this.saveDraftUseCase = saveDraftUseCase;
        this.snapshotRepo = snapshotRepo;
        this.publishRuleUseCase = publishRuleUseCase;
        this.kieEngineRepo = kieEngineRepo;
        this.createKieEngineUseCase = createKieEngineUseCase;
        this.kieDraftRepo = kieDraftRepo;
        this.saveKieDraftUseCase = saveKieDraftUseCase;
        this.kieSnapshotRepo = kieSnapshotRepo;
        this.publishKieUseCase = publishKieUseCase;
        this.connectorRepo = connectorRepo;
        this.mlBindingRepo = mlBindingRepo;
        this.mlVersionRepo = mlVersionRepo;
        this.changeRequestServiceProvider = changeRequestServiceProvider;
        this.jsonMapper = jsonMapper;
    }

    @Override
    public ExportableSnapshot loadPublishedSnapshot(String engineType, String engineKey, int versionNumber) {
        EngineKey key = new EngineKey(engineKey);
        String tenantId = TenantContextHolder.currentId();
        List<String> connectorKeys = connectorRepo.getEngineBindings(engineType, engineKey).stream()
            .filter(ConnectorBinding::enabled)
            .map(ConnectorBinding::connectorKey)
            .toList();
        List<String> mlRefs = mlBindingRepo.getBindings(tenantId, engineType, engineKey).stream()
            .filter(MlModelBinding::enabled)
            .map(b -> b.modelKey() + ":" + b.modelVersion())
            .toList();

        if ("APACHE_KIE_DMN".equalsIgnoreCase(engineType)) {
            KieEngine engine = kieEngineRepo.findByEngineKey(key).orElseThrow(() -> new EngineNotFoundException(engineKey));
            KieDmnSnapshot snap = kieSnapshotRepo.findByEngineKeyAndVersion(key, versionNumber)
                .orElseThrow(() -> new KieDmnPublishedSnapshotNotFoundException(engineKey, versionNumber));
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("engineType", "APACHE_KIE_DMN");
            payload.put("engineKey", engineKey);
            payload.put("name", engine.name());
            payload.put("description", engine.description() == null ? "" : engine.description());
            payload.put("modelNamespace", engine.modelNamespace() == null ? "" : engine.modelNamespace());
            payload.put("modelName", engine.modelName() == null ? "" : engine.modelName());
            payload.put("dmnXml", snap.dmnXml());
            return new ExportableSnapshot(payload, connectorKeys, mlRefs);
        }

        DecisionEngine engine = engineRepo.findByEngineKey(key).orElseThrow(() -> new EngineNotFoundException(engineKey));
        RuleSnapshot snap = snapshotRepo.findByEngineKeyAndVersion(key, versionNumber)
            .orElseThrow(() -> new PublishedSnapshotNotFoundException(engineKey, versionNumber));
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("engineType", "NATIVE");
        payload.put("engineKey", engineKey);
        payload.put("name", engine.name());
        payload.put("description", engine.description() == null ? "" : engine.description());
        payload.put("contractJson", jsonMapper.writeValueAsString(snap.contractSnapshot()));
        payload.put("ruleDefinitionJson", jsonMapper.writeValueAsString(snap.ruleDefinition()));
        return new ExportableSnapshot(payload, connectorKeys, mlRefs);
    }

    @Override
    public List<String> findMissingConnectorKeys(String tenantId, List<String> requiredConnectorKeys) {
        List<String> missing = new ArrayList<>();
        for (String key : requiredConnectorKeys) {
            if (!connectorRepo.existsByKey(key)) {
                missing.add(key);
            }
        }
        return missing;
    }

    @Override
    public List<String> findMissingMlModelRefs(String tenantId, List<String> requiredMlModelRefs) {
        List<String> missing = new ArrayList<>();
        for (String ref : requiredMlModelRefs) {
            String[] parts = ref.split(":");
            if (parts.length != 2) {
                missing.add(ref);
                continue;
            }
            if (mlVersionRepo.findByKeyAndVersion(tenantId, parts[0], Integer.parseInt(parts[1])).isEmpty()) {
                missing.add(ref);
            }
        }
        return missing;
    }

    @Override
    public void applyDraftFromBundle(String engineType, String engineKey, Map<String, Object> payload, String actorId) {
        EngineKey key = new EngineKey(engineKey);
        if ("APACHE_KIE_DMN".equalsIgnoreCase(engineType)) {
            if (kieEngineRepo.findByEngineKey(key).isEmpty()) {
                createKieEngineUseCase.create(new CreateKieEngineCommand(
                    key,
                    String.valueOf(payload.getOrDefault("name", engineKey)),
                    String.valueOf(payload.getOrDefault("description", "")),
                    String.valueOf(payload.getOrDefault("modelNamespace", "")),
                    String.valueOf(payload.getOrDefault("modelName", engineKey))
                ));
            }
            Long expectedVersion = kieDraftRepo.findByEngineKey(key).map(KieDmnDraft::version).orElse(null);
            saveKieDraftUseCase.save(new SaveKieDmnDraftCommand(
                key,
                String.valueOf(payload.get("dmnXml")),
                expectedVersion,
                actorId
            ));
            return;
        }

        EngineContract contract = jsonMapper.readValue(String.valueOf(payload.get("contractJson")), EngineContract.class);
        DecisionTableDefinition def = jsonMapper.readValue(String.valueOf(payload.get("ruleDefinitionJson")), DecisionTableDefinition.class);
        if (engineRepo.findByEngineKey(key).isEmpty()) {
            createEngineUseCase.create(new CreateEngineCommand(
                key,
                String.valueOf(payload.getOrDefault("name", engineKey)),
                String.valueOf(payload.getOrDefault("description", "")),
                contract
            ));
        }
        Long expectedVersion = draftRepo.findByEngineKey(key).map(RuleDraft::version).orElse(null);
        saveDraftUseCase.save(new SaveRuleDraftCommand(engineKey, def, expectedVersion, actorId));
    }

    @Override
    public int publishCurrentDraft(
        String engineType, String engineKey, String releaseNotes,
        String actorId, String approverId, String correlationId, String idempotencyKey
    ) {
        EngineKey key = new EngineKey(engineKey);
        if ("APACHE_KIE_DMN".equalsIgnoreCase(engineType)) {
            Long draftVersion = kieDraftRepo.findByEngineKey(key).map(KieDmnDraft::version).orElse(null);
            return publishKieUseCase.publish(new PublishKieDmnCommand(
                engineKey, draftVersion, releaseNotes, idempotencyKey, actorId, correlationId, approverId
            )).snapshot().versionNumber();
        }
        Long draftVersion = draftRepo.findByEngineKey(key).map(RuleDraft::version).orElse(null);
        return publishRuleUseCase.publish(new PublishRuleCommand(
            engineKey, draftVersion, releaseNotes, idempotencyKey, actorId, correlationId, approverId
        )).snapshot().versionNumber();
    }

    @Override
    public boolean requiresFourEyes(String engineType, String engineKey) {
        EngineKey key = new EngineKey(engineKey);
        if ("APACHE_KIE_DMN".equalsIgnoreCase(engineType)) {
            return kieEngineRepo.findByEngineKey(key).map(e -> e.policies().governancePolicy().fourEyesRequired()).orElse(false);
        }
        return engineRepo.findByEngineKey(key).map(e -> e.policies().governancePolicy().fourEyesRequired()).orElse(false);
    }

    @Override
    public String createPromoteBundleChangeRequest(
        String engineType, String engineKey, String checksumSha256,
        String reason, Map<String, Object> snapshotPayload, ActorPrincipal requester
    ) {
        ChangeRequestManagementService crService = changeRequestServiceProvider.getObject();
        ChangeRequest created = crService.createPending(
            engineType,
            engineKey,
            ChangeRequestType.PROMOTE_BUNDLE,
            requester,
            null,
            checksumSha256,
            null,
            snapshotPayload,
            null,
            null,
            reason
        );
        return created.id();
    }
}
