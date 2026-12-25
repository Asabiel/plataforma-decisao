package com.plataformadecisao.controlplane.mlregistry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.plataformadecisao.controlplane.mlregistry.application.service.MlModelBindingService;
import com.plataformadecisao.controlplane.mlregistry.application.service.MlModelOutboxRelayService;
import com.plataformadecisao.controlplane.mlregistry.application.service.MlModelRegistryService;
import com.plataformadecisao.controlplane.mlregistry.application.service.MlModelRegistryService.CreateModelCommand;
import com.plataformadecisao.controlplane.mlregistry.domain.exception.MlRegistryExceptions.InvalidMlArtifactException;
import com.plataformadecisao.controlplane.mlregistry.domain.exception.MlRegistryExceptions.InvalidMlBindingException;
import com.plataformadecisao.controlplane.mlregistry.domain.exception.MlRegistryExceptions.MlArtifactTooLargeException;
import com.plataformadecisao.controlplane.mlregistry.domain.exception.MlRegistryExceptions.MlModelAlreadyExistsException;
import com.plataformadecisao.controlplane.mlregistry.domain.exception.MlRegistryExceptions.MlModelInUseException;
import com.plataformadecisao.controlplane.mlregistry.domain.exception.MlRegistryExceptions.MlModelNotFoundException;
import com.plataformadecisao.controlplane.mlregistry.domain.model.MlModel;
import com.plataformadecisao.controlplane.mlregistry.domain.model.MlModelOutboxEvent;
import com.plataformadecisao.controlplane.mlregistry.domain.model.MlModelVersion;
import com.plataformadecisao.controlplane.mlregistry.domain.port.out.MlRegistryPorts.EngineMlBindingRepositoryPort;
import com.plataformadecisao.controlplane.mlregistry.domain.port.out.MlRegistryPorts.MlModelEventPublisherPort;
import com.plataformadecisao.controlplane.mlregistry.domain.port.out.MlRegistryPorts.MlModelOutboxRepositoryPort;
import com.plataformadecisao.controlplane.mlregistry.domain.port.out.MlRegistryPorts.MlModelRepositoryPort;
import com.plataformadecisao.controlplane.mlregistry.domain.port.out.MlRegistryPorts.MlModelVersionRepositoryPort;
import com.plataformadecisao.controlplane.mlregistry.domain.port.out.MlRegistryPorts.ModelArtifactStoragePort;
import com.plataformadecisao.core.ml.MlChecksum;
import com.plataformadecisao.core.ml.MlFieldSchema;
import com.plataformadecisao.core.ml.MlModelBinding;
import com.plataformadecisao.core.ml.MlModelFormat;
import com.plataformadecisao.core.ml.MlModelStatus;
import com.plataformadecisao.core.ml.onnx.OnnxMinimalModelBuilder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MlRegistryServicesTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-25T12:00:00Z"), ZoneOffset.UTC);

    private MlModelRepositoryPort modelRepo;
    private MlModelVersionRepositoryPort versionRepo;
    private ModelArtifactStoragePort storage;
    private EngineMlBindingRepositoryPort bindingRepo;
    private MlModelOutboxRepositoryPort outboxRepo;
    private MlModelEventPublisherPort publisher;
    private MlModelRegistryService registryService;
    private MlModelBindingService bindingService;
    private MlModelOutboxRelayService relayService;

    @BeforeEach
    void setUp() {
        modelRepo = mock(MlModelRepositoryPort.class);
        versionRepo = mock(MlModelVersionRepositoryPort.class);
        storage = mock(ModelArtifactStoragePort.class);
        bindingRepo = mock(EngineMlBindingRepositoryPort.class);
        outboxRepo = mock(MlModelOutboxRepositoryPort.class);
        publisher = mock(MlModelEventPublisherPort.class);
        registryService = new MlModelRegistryService(modelRepo, versionRepo, storage, bindingRepo, outboxRepo, 10_000, CLOCK);
        bindingService = new MlModelBindingService(bindingRepo, versionRepo, CLOCK);
        relayService = new MlModelOutboxRelayService(outboxRepo, publisher, CLOCK);
    }

    @Test
    void shouldCreateUploadDownloadAndDeprecateModels() {
        when(modelRepo.existsByKey("default", "risk-onnx")).thenReturn(false);
        when(modelRepo.save(any())).thenAnswer(i -> i.getArgument(0));
        when(versionRepo.save(any())).thenAnswer(i -> i.getArgument(0));
        when(outboxRepo.save(any())).thenAnswer(i -> i.getArgument(0));
        when(storage.store(anyString(), anyString(), any())).thenReturn("grid-1");

        MlModel created = registryService.createModel(
            new CreateModelCommand("risk-onnx", "Risco ONNX", "Score", MlModelFormat.ONNX),
            "alice"
        );
        assertThat(created.modelKey()).isEqualTo("risk-onnx");
        assertThat(created.status()).isEqualTo(MlModelStatus.ACTIVE);

        when(modelRepo.existsByKey("default", "risk-onnx")).thenReturn(true);
        assertThatThrownBy(() -> registryService.createModel(new CreateModelCommand("risk-onnx", "Dup", "", MlModelFormat.ONNX), "alice"))
            .isInstanceOf(MlModelAlreadyExistsException.class)
            .satisfies(e -> assertThat(((MlModelAlreadyExistsException) e).getCode()).isEqualTo("ML_MODEL_ALREADY_EXISTS"));

        assertThatThrownBy(() -> registryService.createModel(new CreateModelCommand("BAD KEY", "x", "", MlModelFormat.ONNX), "a"))
            .isInstanceOf(InvalidMlArtifactException.class)
            .satisfies(e -> assertThat(((InvalidMlArtifactException) e).getCode()).isEqualTo("INVALID_ML_ARTIFACT"));
        assertThatThrownBy(() -> registryService.createModel(new CreateModelCommand("ok-key", " ", "", MlModelFormat.ONNX), "a"))
            .isInstanceOf(InvalidMlArtifactException.class);
        assertThatThrownBy(() -> registryService.createModel(new CreateModelCommand("ok-key", "Ok", "", null), "a"))
            .isInstanceOf(InvalidMlArtifactException.class);
        assertThatThrownBy(() -> registryService.createModel(null, "a"))
            .isInstanceOf(InvalidMlArtifactException.class);

        byte[] onnx = OnnxMinimalModelBuilder.buildLinearModel("g", List.of("renda"), "prob", new float[]{0.001f}, 0.0f, true);
        when(modelRepo.findByKey("default", "risk-onnx")).thenReturn(Optional.of(created));
        MlModelVersion v1 = registryService.uploadVersion("risk-onnx", "risk.onnx", onnx, "v1", "alice");
        assertThat(v1.versionNumber()).isEqualTo(1);
        assertThat(v1.checksumSha256()).isEqualTo(MlChecksum.computeSha256(onnx));
        verify(outboxRepo).save(any(MlModelOutboxEvent.class));

        // Exact max size boundary (10_000) succeeds when padded
        assertThatThrownBy(() -> registryService.uploadVersion("missing", "x.onnx", onnx, "", "a"))
            .isInstanceOf(MlModelNotFoundException.class);
        MlModelVersion vNullMeta = registryService.uploadVersion("risk-onnx", null, onnx, null, "alice");
        assertThat(vNullMeta.releaseNotes()).isEmpty();
        assertThatThrownBy(() -> registryService.uploadVersion("risk-onnx", "null.onnx", null, "", "a"))
            .isInstanceOf(InvalidMlArtifactException.class);

        // PMML format upload
        String pmmlXml = """
            <PMML xmlns="http://www.dmg.org/PMML-4_4" version="4.4">
              <Header/>
              <DataDictionary>
                <DataField name="score" optype="continuous" dataType="double"/>
              </DataDictionary>
              <RegressionModel modelName="reg" functionName="regression">
                <MiningSchema>
                  <MiningField name="score" usageType="active"/>
                </MiningSchema>
                <Output>
                  <OutputField name="pred" feature="predictedValue" dataType="double"/>
                </Output>
                <RegressionTable intercept="0.1">
                  <NumericPredictor name="score" coefficient="0.01"/>
                </RegressionTable>
              </RegressionModel>
            </PMML>
            """;
        MlModel pmmlModel = new MlModel("m2", "default", "risk-pmml", "PMML", "", MlModelFormat.PMML, MlModelStatus.ACTIVE, 0, "alice", 0L, CLOCK.instant(), CLOCK.instant());
        when(modelRepo.findByKey("default", "risk-pmml")).thenReturn(Optional.of(pmmlModel));
        MlModelVersion pmmlV1 = registryService.uploadVersion("risk-pmml", "risk.pmml", pmmlXml.getBytes(StandardCharsets.UTF_8), "pmml", "alice");
        assertThat(pmmlV1.format()).isEqualTo(MlModelFormat.PMML);

        // Exact max size boundary (10_000 bytes) succeeds
        String paddedPmml = pmmlXml + " ".repeat(10_000 - pmmlXml.getBytes(StandardCharsets.UTF_8).length);
        assertThat(paddedPmml.getBytes(StandardCharsets.UTF_8)).hasSize(10_000);
        MlModelVersion pmmlExact = registryService.uploadVersion("risk-pmml", "exact.pmml", paddedPmml.getBytes(StandardCharsets.UTF_8), "exact", "alice");
        assertThat(pmmlExact.format()).isEqualTo(MlModelFormat.PMML);

        when(versionRepo.findByKeyAndVersion("default", "risk-onnx", 99)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> registryService.getVersion("risk-onnx", 99))
            .isInstanceOf(MlModelNotFoundException.class);

        when(versionRepo.findByKeyAndVersion("default", "risk-onnx", 1)).thenReturn(Optional.of(v1));
        when(storage.load("grid-1")).thenReturn(onnx);
        assertThat(registryService.downloadArtifact("risk-onnx", 1).content()).isEqualTo(onnx);

        when(storage.load("grid-1")).thenReturn("corrupted".getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> registryService.downloadArtifact("risk-onnx", 1))
            .isInstanceOf(InvalidMlArtifactException.class);

        assertThatThrownBy(() -> registryService.uploadVersion("risk-onnx", "empty.onnx", new byte[0], "", "a"))
            .isInstanceOf(InvalidMlArtifactException.class);
        assertThatThrownBy(() -> registryService.uploadVersion("risk-onnx", "big.onnx", new byte[10_001], "", "a"))
            .isInstanceOf(MlArtifactTooLargeException.class)
            .satisfies(e -> assertThat(((MlArtifactTooLargeException) e).getCode()).isEqualTo("MODEL_ARTIFACT_TOO_LARGE"));
        assertThatThrownBy(() -> registryService.uploadVersion("risk-onnx", "bad.onnx", new byte[]{0, 1, 2, 3}, "", "a"))
            .isInstanceOf(InvalidMlArtifactException.class);

        when(bindingRepo.isModelInUse("default", "risk-onnx")).thenReturn(true);
        assertThatThrownBy(() -> registryService.deprecateModel("risk-onnx"))
            .isInstanceOf(MlModelInUseException.class)
            .satisfies(e -> assertThat(((MlModelInUseException) e).getCode()).isEqualTo("ML_MODEL_IN_USE"));

        when(bindingRepo.isModelInUse("default", "risk-onnx")).thenReturn(false);
        assertThat(registryService.deprecateModel("risk-onnx").status()).isEqualTo(MlModelStatus.DEPRECATED);

        when(modelRepo.findAllByTenant("default")).thenReturn(List.of(created));
        assertThat(registryService.listModels()).hasSize(1);
        when(versionRepo.findAllByKey("default", "risk-onnx")).thenReturn(List.of(v1));
        assertThat(registryService.listVersions("risk-onnx")).hasSize(1);

        when(modelRepo.findByKey("default", "missing")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> registryService.getModel("missing"))
            .isInstanceOf(MlModelNotFoundException.class)
            .satisfies(e -> assertThat(((MlModelNotFoundException) e).getCode()).isEqualTo("ML_MODEL_NOT_FOUND"));
    }

    @Test
    void shouldValidateBindingsAndRelayOutbox() {
        MlModelVersion v1 = new MlModelVersion(
            "v1", "default", "risk-onnx", 1, MlModelFormat.ONNX, "chk", 10, "g1",
            List.of(new MlFieldSchema("renda", "float", true)),
            List.of(new MlFieldSchema("prob", "float", true)),
            "ONNX", "notes", "alice", CLOCK.instant()
        );
        when(bindingRepo.engineExists("default", "NATIVE", "credito")).thenReturn(true);
        when(versionRepo.findByKeyAndVersion("default", "risk-onnx", 1)).thenReturn(Optional.of(v1));

        MlModelBinding valid = new MlModelBinding("b1", "risk-onnx", 1, MlModelFormat.ONNX, Map.of("renda", "renda"), Map.of("prob", "score"), true, true);
        assertThat(bindingService.saveBindings("NATIVE", "credito", List.of(valid), "alice")).hasSize(1);
        verify(bindingRepo).saveBindings(eq("default"), eq("NATIVE"), eq("credito"), eq(List.of(valid)), eq("alice"), any());
        assertThat(bindingService.saveBindings("NATIVE", "credito", null, "alice")).isEmpty();
        when(bindingRepo.getBindings("default", "NATIVE", "credito")).thenReturn(List.of(valid));
        assertThat(bindingService.getBindings("NATIVE", "credito")).hasSize(1);

        MlModelBinding pmmlOnNative = new MlModelBinding("b-pmml", "risk-pmml", 1, MlModelFormat.PMML, Map.of("renda", "renda"), Map.of("prob", "score"), true, false);
        assertThatThrownBy(() -> bindingService.saveBindings("NATIVE", "credito", List.of(pmmlOnNative), "alice"))
            .isInstanceOf(InvalidMlBindingException.class);

        when(versionRepo.findByKeyAndVersion("default", "missing-model", 1)).thenReturn(Optional.empty());
        MlModelBinding missingModel = new MlModelBinding("b-miss", "missing-model", 1, MlModelFormat.ONNX, Map.of("renda", "renda"), Map.of("prob", "score"), true, false);
        assertThatThrownBy(() -> bindingService.saveBindings("NATIVE", "credito", List.of(missingModel), "alice"))
            .isInstanceOf(MlModelNotFoundException.class);

        MlModelBinding wrongFmt = new MlModelBinding("b1", "risk-onnx", 1, MlModelFormat.PMML, Map.of("renda", "renda"), Map.of("prob", "score"), true, false);
        assertThatThrownBy(() -> bindingService.saveBindings("NATIVE", "credito", List.of(wrongFmt), "alice"))
            .isInstanceOf(InvalidMlBindingException.class)
            .satisfies(e -> assertThat(((InvalidMlBindingException) e).getCode()).isEqualTo("INVALID_ML_BINDING"));

        MlModelBinding badInput = new MlModelBinding("b1", "risk-onnx", 1, MlModelFormat.ONNX, Map.of("renda", "inexistente"), Map.of("prob", "score"), true, false);
        assertThatThrownBy(() -> bindingService.saveBindings("NATIVE", "credito", List.of(badInput), "alice"))
            .isInstanceOf(InvalidMlBindingException.class);

        MlModelBinding badOutput = new MlModelBinding("b1", "risk-onnx", 1, MlModelFormat.ONNX, Map.of("renda", "renda"), Map.of("inexistente", "score"), true, false);
        assertThatThrownBy(() -> bindingService.saveBindings("NATIVE", "credito", List.of(badOutput), "alice"))
            .isInstanceOf(InvalidMlBindingException.class);

        when(bindingRepo.engineExists("default", "NATIVE", "missing")).thenReturn(false);
        assertThatThrownBy(() -> bindingService.getBindings("NATIVE", "missing"))
            .isInstanceOf(MlModelNotFoundException.class);
        assertThatThrownBy(() -> bindingService.saveBindings("NATIVE", "missing", List.of(), "a"))
            .isInstanceOf(MlModelNotFoundException.class);

        MlModelOutboxEvent evOk = new MlModelOutboxEvent("e1", "default", "m1", 1, MlModelFormat.ONNX, "chk", 10, "PENDING", 0, CLOCK.instant(), null);
        MlModelOutboxEvent evFail = new MlModelOutboxEvent("e2", "default", "m2", 1, MlModelFormat.PMML, "chk", 10, "PENDING", 1, CLOCK.instant(), null);
        when(outboxRepo.findPending(10)).thenReturn(List.of(evOk, evFail));
        doThrow(new RuntimeException("kafka down")).when(publisher).publish(evFail);

        assertThat(relayService.relayPending(10)).isEqualTo(1);
        verify(outboxRepo).markPublished(eq("e1"), any());
        verify(outboxRepo).markFailed(eq("e2"), eq(2));
    }
}
