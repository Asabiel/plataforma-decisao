package com.plataformadecisao.kieruntime.heartbeat.application.service;

import com.plataformadecisao.kieruntime.evaluation.domain.model.KieRuntimeIdentity;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieRuntimeState;
import com.plataformadecisao.kieruntime.evaluation.domain.port.in.GetKieRuntimeInfoUseCase;
import com.plataformadecisao.kieruntime.heartbeat.domain.model.KieRuntimeHeartbeat;
import com.plataformadecisao.kieruntime.heartbeat.domain.port.in.EmitKieHeartbeatUseCase;
import com.plataformadecisao.kieruntime.heartbeat.domain.port.out.KieHeartbeatPublisherPort;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Constrói e publica heartbeats preservando a autonomia síncrona da instância:
 * falhas transitórias do broker são registradas apenas em {@code WARN} (RN-008).
 */
public class KieHeartbeatEmissionService implements EmitKieHeartbeatUseCase {

    private static final Logger log = LoggerFactory.getLogger(KieHeartbeatEmissionService.class);

    private final GetKieRuntimeInfoUseCase getRuntimeInfoUseCase;
    private final KieHeartbeatPublisherPort publisherPort;
    private final Clock clock;
    private final String hostAddress;
    private final AtomicBoolean shuttingDown = new AtomicBoolean(false);

    public KieHeartbeatEmissionService(
        GetKieRuntimeInfoUseCase getRuntimeInfoUseCase,
        KieHeartbeatPublisherPort publisherPort,
        Clock clock,
        String hostAddress
    ) {
        this.getRuntimeInfoUseCase = Objects.requireNonNull(getRuntimeInfoUseCase);
        this.publisherPort = Objects.requireNonNull(publisherPort);
        this.clock = Objects.requireNonNull(clock);
        this.hostAddress = hostAddress;
    }

    @Override
    public boolean emitCurrentState() {
        if (shuttingDown.get()) {
            return false;
        }
        return sendHeartbeat(KieRuntimeHeartbeat.LIFECYCLE_RUNNING);
    }

    @Override
    public boolean emitShutdown() {
        if (!shuttingDown.compareAndSet(false, true)) {
            return false;
        }
        return sendHeartbeat(KieRuntimeHeartbeat.LIFECYCLE_SHUTDOWN);
    }

    private boolean sendHeartbeat(String lifecycleState) {
        KieRuntimeState state = getRuntimeInfoUseCase.getInfo();
        KieRuntimeHeartbeat heartbeat = new KieRuntimeHeartbeat(
            KieRuntimeIdentity.ENGINE_TYPE,
            state.engineKey(),
            state.instanceId(),
            state.activeVersion(),
            state.startedAt(),
            Instant.now(clock),
            hostAddress,
            state.compilationTimeMs(),
            state.executionsLastMinute(),
            lifecycleState,
            state.nodeName(),
            state.podNamespace()
        );
        try {
            publisherPort.publish(heartbeat);
            return true;
        } catch (RuntimeException ex) {
            log.warn(
                "Falha ao emitir heartbeat KIE (engineKey={}, instanceId={}, activeVersion={}, lifecycleState={}): {}",
                heartbeat.engineKey().value(),
                heartbeat.instanceId(),
                heartbeat.activeVersion(),
                lifecycleState,
                ex.getMessage()
            );
            return false;
        }
    }
}
