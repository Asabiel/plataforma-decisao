package com.plataformadecisao.kieruntime.onda4;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.ml.MlChecksum;
import com.plataformadecisao.core.ml.MlModelBinding;
import com.plataformadecisao.core.ml.MlModelFormat;
import com.plataformadecisao.core.ml.onnx.OnnxMinimalModelBuilder;
import com.plataformadecisao.kieruntime.heartbeat.domain.model.KieRuntimeHeartbeat;
import com.plataformadecisao.kieruntime.ml.adapter.in.messaging.KieMlModelPublishedKafkaListener;
import com.plataformadecisao.kieruntime.ml.application.service.KieMlModelExecutionService;
import com.plataformadecisao.kieruntime.ml.domain.exception.KieMlModelNotReadyException;
import com.plataformadecisao.kieruntime.ml.domain.port.KieMlArtifactFetchPort;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class KieRuntimeOnda4Test {

    private static final String SCORECARD_PMML = """
        <PMML version="4.4">
          <DataDictionary><DataField name="renda" dataType="double"/></DataDictionary>
          <Scorecard initialScore="100">
            <MiningSchema><MiningField name="renda" usageType="active"/></MiningSchema>
            <Output><OutputField name="score" dataType="double"/></Output>
            <Characteristics>
              <Characteristic>
                <Attribute partialScore="250"><SimplePredicate field="renda" operator="greaterOrEqual" value="5000"/></Attribute>
              </Characteristic>
            </Characteristics>
          </Scorecard>
        </PMML>
        """;

    @Test
    void shouldExecuteBothPmmlAndOnnxModelsAndHandleFailOpenFailClosed() {
        byte[] pmml = SCORECARD_PMML.getBytes(StandardCharsets.UTF_8);
        String pmmlChk = MlChecksum.computeSha256(pmml);
        byte[] onnx = OnnxMinimalModelBuilder.buildLinearModel("g", List.of("renda"), "prob", new float[]{0.0005f}, 0.0f, true);
        String onnxChk = MlChecksum.computeSha256(onnx);
        KieMlArtifactFetchPort fetchPort = mock(KieMlArtifactFetchPort.class);

        KieMlModelExecutionService svc = new KieMlModelExecutionService(fetchPort, "tenant-a", "credito-dmn");
        MlModelBinding pmmlBinding = new MlModelBinding("b1", "score-pmml", 1, MlModelFormat.PMML, Map.of("renda", "renda"), Map.of("score", "scorePmml"), true, true);
        MlModelBinding onnxBinding = new MlModelBinding("b2", "risk-onnx", 1, MlModelFormat.ONNX, Map.of("renda", "renda"), Map.of("prob", "riskProb"), true, false);
        svc.updateBindings(List.of(pmmlBinding, onnxBinding));

        // Fail-closed when PMML missing
        assertThatThrownBy(() -> svc.execute(Map.of("renda", 6000)))
            .isInstanceOf(KieMlModelNotReadyException.class)
            .satisfies(e -> assertThat(((KieMlModelNotReadyException) e).getCode()).isEqualTo("ML_MODEL_NOT_READY"));

        // Load PMML, leave ONNX missing (fail-open)
        svc.loadModel("score-pmml", 1, MlModelFormat.PMML, pmml, pmmlChk);
        var partial = svc.execute(Map.of("renda", 6000));
        assertThat((BigDecimal) partial.enrichedInput().get("scorePmml")).isEqualByComparingTo("350");
        assertThat(partial.appliedModels()).hasSize(2);
        assertThat(partial.appliedModels().get(0).fallbackUsed()).isFalse();
        assertThat(partial.appliedModels().get(1).fallbackUsed()).isTrue();

        // Checksum mismatch rejected
        assertThatThrownBy(() -> svc.loadModel("x", 1, MlModelFormat.ONNX, onnx, "bad"))
            .isInstanceOf(IllegalArgumentException.class);

        // Evict + refresh both
        svc.evictModel("score-pmml", 1);
        when(fetchPort.fetchBindings("tenant-a", "credito-dmn")).thenReturn(List.of(pmmlBinding, onnxBinding));
        when(fetchPort.fetchArtifact("tenant-a", "score-pmml", 1)).thenReturn(new KieMlArtifactFetchPort.FetchedArtifact(pmml, pmmlChk));
        when(fetchPort.fetchArtifact("tenant-a", "risk-onnx", 1)).thenReturn(new KieMlArtifactFetchPort.FetchedArtifact(onnx, onnxChk));
        svc.refreshFromControlPlane();
        var full = svc.execute(Map.of("renda", 6000));
        assertThat(full.appliedModels()).allMatch(m -> !m.fallbackUsed());
        assertThat(full.enrichedInput()).containsKeys("scorePmml", "riskProb");

        // Disabled binding skipped
        svc.updateBindings(List.of(new MlModelBinding("b1", "score-pmml", 1, MlModelFormat.PMML, Map.of("renda", "renda"), Map.of("score", "scorePmml"), false, true)));
        assertThat(svc.execute(Map.of("renda", 6000)).appliedModels()).isEmpty();

        // Empty bindings & null input
        svc.updateBindings(List.of());
        assertThat(svc.execute(null).appliedModels()).isEmpty();

        // Listener filters tenantId
        KieMlModelPublishedKafkaListener listener = new KieMlModelPublishedKafkaListener(svc, JsonMapper.builder().build(), "tenant-a");
        listener.onModelPublished("{\"tenantId\":\"tenant-b\",\"modelKey\":\"x\"}");
        listener.onModelPublished("{\"tenantId\":\"tenant-a\",\"modelKey\":\"x\"}");

        // Heartbeat default tenantId
        KieRuntimeHeartbeat hb = new KieRuntimeHeartbeat("APACHE_KIE_DMN", new EngineKey("credito-dmn"), "kie-1", 1, Instant.now(), Instant.now(), "127.0.0.1", 1.2);
        assertThat(hb.tenantId()).isEqualTo("default");
    }
}
