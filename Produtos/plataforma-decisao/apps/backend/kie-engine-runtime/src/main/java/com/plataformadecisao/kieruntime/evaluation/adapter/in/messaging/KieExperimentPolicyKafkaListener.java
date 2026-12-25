package com.plataformadecisao.kieruntime.evaluation.adapter.in.messaging;

import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.experiment.ExperimentMode;
import com.plataformadecisao.core.experiment.ExperimentPolicy;
import com.plataformadecisao.core.experiment.ExperimentStatus;
import com.plataformadecisao.kieruntime.evaluation.domain.model.ActiveKieExperimentSlot;
import com.plataformadecisao.kieruntime.evaluation.domain.model.CompiledKieSnapshot;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieRuntimeIdentity;
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.CompiledKieSnapshotStorePort;
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.ControlPlaneKieSnapshotClientPort;
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.KieDmnCompilerPort;
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.KieExperimentSlotStorePort;
import java.time.Instant;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Component
public class KieExperimentPolicyKafkaListener {

    private static final Logger log = LoggerFactory.getLogger(KieExperimentPolicyKafkaListener.class);

    private final KieRuntimeIdentity identity;
    private final CompiledKieSnapshotStorePort snapshotStore;
    private final KieExperimentSlotStorePort slotStore;
    private final ControlPlaneKieSnapshotClientPort bootstrapClient;
    private final KieDmnCompilerPort compilerPort;
    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    public KieExperimentPolicyKafkaListener(
        KieRuntimeIdentity identity,
        CompiledKieSnapshotStorePort snapshotStore,
        KieExperimentSlotStorePort slotStore,
        ControlPlaneKieSnapshotClientPort bootstrapClient,
        KieDmnCompilerPort compilerPort
    ) {
        this.identity = identity;
        this.snapshotStore = snapshotStore;
        this.slotStore = slotStore;
        this.bootstrapClient = bootstrapClient;
        this.compilerPort = compilerPort;
    }

    @KafkaListener(
        topics = "${app.kafka.topics.experiments-policy:plataforma-decisao.experiments.policy.v1}",
        groupId = "#{@kieRuntimeKafkaGroupId + '.exp'}",
        autoStartup = "${app.kafka.consumer.auto-startup:true}"
    )
    public void onPolicyEvent(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) {
            return;
        }
        JsonNode root = jsonMapper.readTree(rawJson);
        String eventId = root.has("eventId") && !root.get("eventId").isNull() ? root.get("eventId").asString() : null;
        if (eventId != null && slotStore.containsExperimentEventId(eventId)) {
            return;
        }
        JsonNode p = root.has("payload") ? root.get("payload") : root;
        String engineType = p.get("engineType").asString();
        String engineKey = p.get("engineKey").asString();
        if (!KieRuntimeIdentity.ENGINE_TYPE.equalsIgnoreCase(engineType)
            || !identity.configuredEngineKey().value().equals(engineKey)) {
            return;
        }
        ExperimentPolicy policy = new ExperimentPolicy(
            p.get("experimentId").asString(),
            engineType,
            engineKey,
            ExperimentMode.valueOf(p.get("mode").asString()),
            p.get("championVersion").asInt(),
            p.get("challengerVersion").asInt(),
            p.get("challengerPercentage").asInt(),
            p.has("routingKeyField") && !p.get("routingKeyField").isNull() ? p.get("routingKeyField").asString() : null,
            p.get("policyVersion").asLong(),
            ExperimentStatus.valueOf(p.get("status").asString())
        );

        if (policy.status() != ExperimentStatus.ACTIVE) {
            slotStore.clearSlotIfNewer(policy.policyVersion(), eventId);
            return;
        }

        Optional<CompiledKieSnapshot> champ = resolveCompiled(identity.configuredEngineKey(), policy.championVersion());
        Optional<CompiledKieSnapshot> chall = resolveCompiled(identity.configuredEngineKey(), policy.challengerVersion());
        if (champ.isPresent() && chall.isPresent()) {
            slotStore.tryApplySlot(new ActiveKieExperimentSlot(policy, champ.get(), chall.get()), eventId);
            log.info("Slot DMN de experimento ativado: engineKey={}, mode={}, v{}/v{} ({}%)",
                engineKey, policy.mode(), policy.championVersion(), policy.challengerVersion(), policy.challengerPercentage());
        } else {
            log.warn("Versões DMN do experimento indisponíveis para {}: champion=v{}, challenger=v{}",
                engineKey, policy.championVersion(), policy.challengerVersion());
        }
    }

    private Optional<CompiledKieSnapshot> resolveCompiled(EngineKey key, int version) {
        Optional<CompiledKieSnapshot> current = snapshotStore.current().filter(s -> s.metadata().versionNumber() == version);
        if (current.isPresent()) {
            return current;
        }
        Optional<CompiledKieSnapshot> cached = slotStore.findCachedVersion(version);
        if (cached.isPresent()) {
            return cached;
        }
        // Pré-compila fora do caminho síncrono de avaliação (RN-015)
        return bootstrapClient.fetchSnapshotByVersion(key, version)
            .map(candidate -> compilerPort.compile(candidate, Instant.now()));
    }
}
