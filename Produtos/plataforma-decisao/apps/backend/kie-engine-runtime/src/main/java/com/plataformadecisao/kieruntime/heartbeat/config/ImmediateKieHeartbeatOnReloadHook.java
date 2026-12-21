package com.plataformadecisao.kieruntime.heartbeat.config;

import com.plataformadecisao.kieruntime.evaluation.domain.model.CompiledKieSnapshotMetadata;
import com.plataformadecisao.kieruntime.evaluation.domain.port.out.KieSnapshotActivatedHookPort;
import com.plataformadecisao.kieruntime.heartbeat.domain.port.in.EmitKieHeartbeatUseCase;
import org.springframework.stereotype.Component;

/**
 * Gancho acionado imediatamente após pré-compilação e ativação atômica de um novo snapshot DMN em memória.
 */
@Component
public class ImmediateKieHeartbeatOnReloadHook implements KieSnapshotActivatedHookPort {

    private final EmitKieHeartbeatUseCase emitHeartbeatUseCase;

    public ImmediateKieHeartbeatOnReloadHook(EmitKieHeartbeatUseCase emitHeartbeatUseCase) {
        this.emitHeartbeatUseCase = emitHeartbeatUseCase;
    }

    @Override
    public void onSnapshotActivated(CompiledKieSnapshotMetadata metadata) {
        emitHeartbeatUseCase.emitCurrentState();
    }
}
