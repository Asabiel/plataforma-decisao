package com.plataformadecisao.runtime.evaluation.adapter.in.messaging;

import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.experiment.ExperimentMode;
import com.plataformadecisao.core.experiment.ExperimentPolicy;
import com.plataformadecisao.core.experiment.ExperimentStatus;
import com.plataformadecisao.runtime.evaluation.domain.model.ActiveExperimentSlot;
import com.plataformadecisao.runtime.evaluation.domain.model.ActiveRuleSnapshot;
import com.plataformadecisao.runtime.evaluation.domain.model.IncomingRuleSnapshot;
import com.plataformadecisao.runtime.evaluation.domain.model.RuntimeIdentity;
import com.plataformadecisao.runtime.evaluation.domain.port.out.ActiveSnapshotStorePort;
import com.plataformadecisao.runtime.evaluation.domain.port.out.BootstrapSnapshotClientPort;
import com.plataformadecisao.runtime.evaluation.domain.port.out.ExperimentSlotStorePort;
import java.time.Instant;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Consumidor Kafka de {@code plataforma-decisao.experiments.policy.v1} (fan-out por réplica) (US-022, RN-023).
 */
@Component
public class ExperimentPolicyKafkaListener {

    private static final Logger log = LoggerFactory.getLogger(ExperimentPolicyKafkaListener.class);

    private final RuntimeIdentity identity;
    private final ActiveSnapshotStorePort snapshotStore;
    private final ExperimentSlotStorePort slotStore;
    private final BootstrapSnapshotClientPort bootstrapClient;
    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    public ExperimentPolicyKafkaListener(
        RuntimeIdentity identity,
        ActiveSnapshotStorePort snapshotStore,
        ExperimentSlotStorePort slotStore,
        BootstrapSnapshotClientPort bootstrapClient
    ) {
        this.identity = identity;
        this.snapshotStore = snapshotStore;
        this.slotStore = slotStore;
        this.bootstrapClient = bootstrapClient;
    }

    @KafkaListener(
        topics = "${app.kafka.topics.experiments-policy:plataforma-decisao.experiments.policy.v1}",
        groupId = "#{@runtimeKafkaGroupId + '.exp'}",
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
        if (!"NATIVE".equalsIgnoreCase(engineType) || !identity.configuredEngineKey().value().equals(engineKey)) {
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
            log.info("Slot de experimento encerrado: engineKey={}, status={}, policyVersion={}",
                engineKey, policy.status(), policy.policyVersion());
            return;
        }

        Optional<ActiveRuleSnapshot> champ = resolveSnapshot(identity.configuredEngineKey(), policy.championVersion());
        Optional<ActiveRuleSnapshot> chall = resolveSnapshot(identity.configuredEngineKey(), policy.challengerVersion());
        if (champ.isPresent() && chall.isPresent()) {
            slotStore.tryApplySlot(new ActiveExperimentSlot(policy, champ.get(), chall.get()), eventId);
            log.info("Slot de experimento ativado: engineKey={}, mode={}, v{}/v{} ({}%)",
                engineKey, policy.mode(), policy.championVersion(), policy.challengerVersion(), policy.challengerPercentage());
        } else {
            log.warn("Versões do experimento não disponíveis para {}: champion=v{}, challenger=v{}",
                engineKey, policy.championVersion(), policy.challengerVersion());
        }
    }

    private Optional<ActiveRuleSnapshot> resolveSnapshot(EngineKey key, int version) {
        Optional<ActiveRuleSnapshot> current = snapshotStore.current().filter(s -> s.versionNumber() == version);
        if (current.isPresent()) {
            return current;
        }
        Optional<ActiveRuleSnapshot> cached = slotStore.findCachedVersion(version);
        if (cached.isPresent()) {
            return cached;
        }
        return bootstrapClient.fetchSnapshotByVersion(key, version)
            .map((IncomingRuleSnapshot inc) -> inc.toActiveSnapshot(Instant.now()));
    }
}
