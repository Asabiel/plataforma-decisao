package com.plataformadecisao.kieruntime.heartbeat.config;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.kieruntime.evaluation.KieRuntimeTestFixtures;
import com.plataformadecisao.kieruntime.evaluation.domain.model.CompiledKieSnapshotMetadata;
import com.plataformadecisao.kieruntime.heartbeat.domain.port.in.EmitKieHeartbeatUseCase;
import java.util.List;
import org.junit.jupiter.api.Test;

class ImmediateKieHeartbeatOnReloadHookTest {

    @Test
    void deveDispararHeartbeatImediatoAposAtivacaoDeSnapshot() {
        EmitKieHeartbeatUseCase emitUseCase = mock(EmitKieHeartbeatUseCase.class);
        ImmediateKieHeartbeatOnReloadHook hook = new ImmediateKieHeartbeatOnReloadHook(emitUseCase);

        hook.onSnapshotActivated(new CompiledKieSnapshotMetadata(
            new EngineKey("credito-scorecard-dmn"),
            "APACHE_KIE_DMN",
            2,
            "sha",
            KieRuntimeTestFixtures.MODEL_NAMESPACE,
            KieRuntimeTestFixtures.MODEL_NAME,
            List.of("DecisaoFinal"),
            10.0,
            KieRuntimeTestFixtures.NOW
        ));

        verify(emitUseCase).emitCurrentState();
    }
}
