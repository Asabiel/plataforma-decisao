package com.plataformadecisao.runtime.onda4;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.ml.MlChecksum;
import com.plataformadecisao.core.ml.MlModelBinding;
import com.plataformadecisao.core.ml.MlModelFormat;
import com.plataformadecisao.core.ml.onnx.OnnxMinimalModelBuilder;
import com.plataformadecisao.runtime.heartbeat.domain.model.RuntimeHeartbeat;
import com.plataformadecisao.runtime.ml.adapter.in.messaging.MlModelPublishedKafkaListener;
import com.plataformadecisao.runtime.ml.application.service.MlModelExecutionService;
import com.plataformadecisao.runtime.ml.domain.exception.MlModelNotReadyException;
import com.plataformadecisao.runtime.ml.domain.port.MlArtifactFetchPort;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class RuntimeOnda4Test {

    @Test
    void shouldExecuteCachedOnnxModelAndHandleFailOpenAndFailClosed() {
        byte[] onnx = OnnxMinimalModelBuilder.buildLinearModel("g", List.of("renda"), "prob", new float[]{0.001f}, 0.0f, true);
        String chk = MlChecksum.computeSha256(onnx);
        MlArtifactFetchPort fetchPort = mock(MlArtifactFetchPort.class);

        MlModelExecutionService svc = new MlModelExecutionService(fetchPort, "tenant-a", "credito");
        MlModelBinding binding = new MlModelBinding("b1", "risk-onnx", 1, MlModelFormat.ONNX, Map.of("renda", "renda"), Map.of("prob", "riskScore"), true, true);
        svc.updateBindings(List.of(binding));

        // Fail-closed when model missing
        assertThatThrownBy(() -> svc.execute(Map.of("renda", 1000)))
            .isInstanceOf(MlModelNotReadyException.class)
            .satisfies(e -> assertThat(((MlModelNotReadyException) e).getCode()).isEqualTo("ML_MODEL_NOT_READY"));

        // Fail-open marks fallbackUsed=true
        MlModelBinding failOpen = new MlModelBinding("b1", "risk-onnx", 1, MlModelFormat.ONNX, Map.of("renda", "renda"), Map.of("prob", "riskScore"), true, false);
        svc.updateBindings(List.of(failOpen));
        var fallbackOut = svc.execute(Map.of("renda", 1000));
        assertThat(fallbackOut.appliedModels()).hasSize(1);
        assertThat(fallbackOut.appliedModels().getFirst().fallbackUsed()).isTrue();

        // Load valid ONNX and execute (exact sigmoid(1.0) = 0.731059)
        svc.loadModel("risk-onnx", 1, MlModelFormat.ONNX, onnx, chk);
        var execOut = svc.execute(Map.of("renda", 1000));
        assertThat((java.math.BigDecimal) execOut.enrichedInput().get("riskScore")).isEqualByComparingTo("0.731059");
        assertThat(execOut.appliedModels().getFirst().fallbackUsed()).isFalse();
        assertThat(execOut.appliedModels().getFirst().modelKey()).isEqualTo("risk-onnx");
        assertThat((java.math.BigDecimal) execOut.appliedModels().getFirst().predictedOutputs().get("riskScore"))
            .isEqualByComparingTo("0.731059");
        assertThat(execOut.appliedModels().getFirst().latencyMs()).isGreaterThanOrEqualTo(0L);

        // Input missing mapped field still executes safely (sigmoid(0) = 0.5)
        assertThat((java.math.BigDecimal) svc.execute(Map.of()).appliedModels().getFirst().predictedOutputs().get("riskScore"))
            .isEqualByComparingTo("0.5");

        // refreshFromControlPlane skips when model already cached, when artifact is null, or when checksum mismatches
        svc.refreshFromControlPlane();
        svc.evictModel("risk-onnx", 1);
        when(fetchPort.fetchBindings("tenant-a", "credito")).thenReturn(List.of(binding));
        when(fetchPort.fetchArtifact("tenant-a", "risk-onnx", 1)).thenReturn(null);
        svc.refreshFromControlPlane();
        assertThatThrownBy(() -> svc.execute(Map.of("renda", 500))).isInstanceOf(MlModelNotReadyException.class);

        when(fetchPort.fetchArtifact("tenant-a", "risk-onnx", 1)).thenReturn(new MlArtifactFetchPort.FetchedArtifact(onnx, "badchk"));
        svc.refreshFromControlPlane();
        assertThatThrownBy(() -> svc.execute(Map.of("renda", 500))).isInstanceOf(MlModelNotReadyException.class);

        // Disabled binding skipped + empty bindings + null input + updateBindings(null)
        svc.updateBindings(List.of(new MlModelBinding("b1", "risk-onnx", 1, MlModelFormat.ONNX, Map.of("renda", "renda"), Map.of("prob", "riskScore"), false, true)));
        assertThat(svc.execute(Map.of("renda", 1000)).appliedModels()).isEmpty();
        svc.updateBindings(null);
        assertThat(svc.execute(null).enrichedInput()).isEmpty();
        assertThat(svc.execute(null).appliedModels()).isEmpty();

        // Reject PMML & bad checksum on load
        assertThatThrownBy(() -> svc.loadModel("p", 1, MlModelFormat.PMML, onnx, chk))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> svc.loadModel("p", 1, MlModelFormat.ONNX, onnx, "deadbeef"))
            .isInstanceOf(IllegalArgumentException.class);

        // Evict + refreshFromControlPlane (skips PMML and disabled)
        svc.evictModel("risk-onnx", 1);
        MlModelBinding pmmlSkipped = new MlModelBinding("b2", "p", 1, MlModelFormat.PMML, Map.of("a", "a"), Map.of("b", "b"), true, false);
        MlModelBinding disabledSkipped = new MlModelBinding("b3", "d", 1, MlModelFormat.ONNX, Map.of("a", "a"), Map.of("b", "b"), false, false);
        when(fetchPort.fetchBindings("tenant-a", "credito")).thenReturn(List.of(binding, pmmlSkipped, disabledSkipped));
        when(fetchPort.fetchArtifact("tenant-a", "risk-onnx", 1)).thenReturn(new MlArtifactFetchPort.FetchedArtifact(onnx, chk));
        svc.refreshFromControlPlane();
        assertThat(svc.execute(Map.of("renda", 500)).appliedModels().getFirst().fallbackUsed()).isFalse();

        // Output mapping referencing nonexistent model output is ignored
        svc.updateBindings(List.of(new MlModelBinding("b4", "risk-onnx", 1, MlModelFormat.ONNX, Map.of("renda", "renda"), Map.of("nope", "x"), true, true)));
        assertThat(svc.execute(Map.of("renda", 500)).appliedModels().getFirst().predictedOutputs()).isEmpty();

        // Integrate into RuntimeEvaluationService
        var snap = new com.plataformadecisao.runtime.evaluation.domain.model.ActiveRuleSnapshot(
            new EngineKey("credito"),
            1,
            new com.plataformadecisao.core.engine.EngineContract(
                List.of(new com.plataformadecisao.core.engine.InputFieldDefinition("renda", com.plataformadecisao.core.engine.FieldType.NUMBER, true, "renda")),
                List.of(new com.plataformadecisao.core.engine.OutputFieldDefinition("decisao", com.plataformadecisao.core.engine.FieldType.STRING, "decisao"))
            ),
            new com.plataformadecisao.core.rule.DecisionTableDefinition(
                com.plataformadecisao.core.rule.HitPolicy.FIRST,
                List.of(new com.plataformadecisao.core.rule.DecisionRule("r1", 0, 0, "ok", true, List.of(), Map.of("decisao", "OK"))),
                Map.of("decisao", "OK")
            ),
            "chk",
            Instant.now(),
            Instant.now()
        );
        svc.updateBindings(List.of(binding));
        var store = mock(com.plataformadecisao.runtime.evaluation.domain.port.out.ActiveSnapshotStorePort.class);
        when(store.current()).thenReturn(java.util.Optional.of(snap));
        var identity = new com.plataformadecisao.runtime.evaluation.domain.model.RuntimeIdentity(new EngineKey("credito"), "inst-1", Instant.now());
        var evalSvc = new com.plataformadecisao.runtime.evaluation.application.service.RuntimeEvaluationService(
            identity,
            store,
            new com.plataformadecisao.core.evaluation.DecisionTableEvaluator(),
            mock(com.plataformadecisao.runtime.evaluation.domain.port.out.RuntimeMetricsPort.class)
        );
        evalSvc.configureMlModels(svc);
        assertThat(evalSvc.evaluate(Map.of("renda", 1000)).appliedModels()).hasSize(1);
        evalSvc.configureMlModels(null);
        assertThat(evalSvc.evaluate(Map.of("renda", 1000)).appliedModels()).isEmpty();

        // Listener filters tenantId
        MlModelPublishedKafkaListener listener = new MlModelPublishedKafkaListener(svc, JsonMapper.builder().build(), "tenant-a");
        listener.onModelPublished("{\"tenantId\":\"tenant-b\",\"modelKey\":\"x\"}");
        listener.onModelPublished("{\"tenantId\":\"tenant-a\",\"modelKey\":\"x\"}");

        // Heartbeat default, blank and explicit tenantId
        RuntimeHeartbeat hb = new RuntimeHeartbeat(new EngineKey("credito"), "inst-1", 1, Instant.now(), Instant.now(), "127.0.0.1");
        assertThat(hb.tenantId()).isEqualTo("default");
        RuntimeHeartbeat hbBlank = new RuntimeHeartbeat(new EngineKey("credito"), "inst-1", 1, Instant.now(), Instant.now(), "127.0.0.1", 0L, "RUNNING", null, null, "  ");
        assertThat(hbBlank.tenantId()).isEqualTo("default");
        RuntimeHeartbeat hbTenant = new RuntimeHeartbeat(new EngineKey("credito"), "inst-1", 1, Instant.now(), Instant.now(), "127.0.0.1", 0L, "RUNNING", null, null, " tenant-x ");
        assertThat(hbTenant.tenantId()).isEqualTo("tenant-x");

        // Null fetchPort constructor fallback
        MlModelExecutionService noopFetch = new MlModelExecutionService(null, " ", "credito");
        noopFetch.refreshFromControlPlane();
        assertThat(noopFetch.execute(Map.of("x", 1)).enrichedInput()).containsEntry("x", 1);
    }
}
