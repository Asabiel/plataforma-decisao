package com.plataformadecisao.runtime.heartbeat.application.service;

import com.plataformadecisao.runtime.evaluation.domain.model.ActiveRuleSnapshot;
import com.plataformadecisao.runtime.evaluation.domain.model.RuntimeIdentity;
import com.plataformadecisao.runtime.evaluation.domain.port.out.ActiveSnapshotStorePort;
import com.plataformadecisao.runtime.evaluation.domain.port.out.ExecutionRateTrackerPort;
import com.plataformadecisao.runtime.heartbeat.domain.model.RuntimeHeartbeat;
import com.plataformadecisao.runtime.heartbeat.domain.port.in.EmitHeartbeatUseCase;
import com.plataformadecisao.runtime.heartbeat.domain.port.out.HeartbeatPublisherPort;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Monta e publica heartbeats periódicos ou imediatos da instância sem interromper a avaliação REST (RN-008).
 */
public class HeartbeatEmissionService implements EmitHeartbeatUseCase {

    private static final Logger log = LoggerFactory.getLogger(HeartbeatEmissionService.class);

    private final RuntimeIdentity identity;
    private final ActiveSnapshotStorePort snapshotStore;
    private final HeartbeatPublisherPort publisher;
    private final Clock clock;
    private final String hostAddress;
    private final ExecutionRateTrackerPort executionRateTracker;
    private final String nodeName;
    private final String podNamespace;
    private final AtomicBoolean shuttingDown = new AtomicBoolean(false);
    private final AtomicReference<Integer> lastReportedVersion = new AtomicReference<>();
    private volatile boolean firstEmissionLogged;

    public HeartbeatEmissionService(
        RuntimeIdentity identity,
        ActiveSnapshotStorePort snapshotStore,
        HeartbeatPublisherPort publisher,
        Clock clock,
        String hostAddress
    ) {
        this(identity, snapshotStore, publisher, clock, hostAddress, ExecutionRateTrackerPort.NOOP, null, null);
    }

    public HeartbeatEmissionService(
        RuntimeIdentity identity,
        ActiveSnapshotStorePort snapshotStore,
        HeartbeatPublisherPort publisher,
        Clock clock,
        String hostAddress,
        ExecutionRateTrackerPort executionRateTracker,
        String nodeName,
        String podNamespace
    ) {
        this.identity = Objects.requireNonNull(identity);
        this.snapshotStore = Objects.requireNonNull(snapshotStore);
        this.publisher = Objects.requireNonNull(publisher);
        this.clock = Objects.requireNonNull(clock);
        this.hostAddress = (hostAddress == null || hostAddress.isBlank()) ? null : hostAddress.trim();
        this.executionRateTracker = Objects.requireNonNull(executionRateTracker);
        this.nodeName = (nodeName == null || nodeName.isBlank()) ? null : nodeName.trim();
        this.podNamespace = (podNamespace == null || podNamespace.isBlank()) ? null : podNamespace.trim();
    }

    @Override
    public boolean emit() {
        if (shuttingDown.get()) {
            return false;
        }
        return sendHeartbeat(RuntimeHeartbeat.LIFECYCLE_RUNNING);
    }

    @Override
    public boolean emitShutdown() {
        if (!shuttingDown.compareAndSet(false, true)) {
            return false;
        }
        return sendHeartbeat(RuntimeHeartbeat.LIFECYCLE_SHUTDOWN);
    }

    private boolean sendHeartbeat(String lifecycleState) {
        Integer activeVersion = snapshotStore.current()
            .map(ActiveRuleSnapshot::versionNumber)
            .orElse(null);

        RuntimeHeartbeat heartbeat = new RuntimeHeartbeat(
            identity.configuredEngineKey(),
            identity.instanceId(),
            activeVersion,
            identity.startedAt(),
            Instant.now(clock),
            hostAddress,
            executionRateTracker.countExecutionsLastMinute(),
            lifecycleState,
            nodeName,
            podNamespace
        );

        try {
            publisher.publish(heartbeat);
            Integer previousVersion = lastReportedVersion.getAndSet(activeVersion);
            if (RuntimeHeartbeat.LIFECYCLE_SHUTDOWN.equals(lifecycleState)
                || !firstEmissionLogged
                || !Objects.equals(previousVersion, activeVersion)) {
                firstEmissionLogged = true;
                log.info(
                    "Heartbeat publicado: engineKey={}, instanceId={}, activeVersion={}, lifecycleState={}, executionsLastMinute={}",
                    heartbeat.engineKey().value(),
                    heartbeat.instanceId(),
                    activeVersion,
                    lifecycleState,
                    heartbeat.executionsLastMinute()
                );
            } else {
                log.debug(
                    "Heartbeat periódico publicado: engineKey={}, instanceId={}, activeVersion={}, executionsLastMinute={}",
                    heartbeat.engineKey().value(),
                    heartbeat.instanceId(),
                    activeVersion,
                    heartbeat.executionsLastMinute()
                );
            }
            return true;
        } catch (RuntimeException ex) {
            log.warn(
                "Falha transitória ao publicar heartbeat (avaliação REST preservada — RN-008): engineKey={}, instanceId={}, activeVersion={}, lifecycleState={}, motivo={}",
                heartbeat.engineKey().value(),
                heartbeat.instanceId(),
                activeVersion,
                lifecycleState,
                ex.getMessage()
            );
            return false;
        }
    }
}
