package com.plataformadecisao.controlplane.mlregistry.application.service;

import com.plataformadecisao.controlplane.mlregistry.domain.exception.MlRegistryExceptions.InvalidMlArtifactException;
import com.plataformadecisao.controlplane.mlregistry.domain.exception.MlRegistryExceptions.MlArtifactTooLargeException;
import com.plataformadecisao.controlplane.mlregistry.domain.exception.MlRegistryExceptions.MlModelAlreadyExistsException;
import com.plataformadecisao.controlplane.mlregistry.domain.exception.MlRegistryExceptions.MlModelInUseException;
import com.plataformadecisao.controlplane.mlregistry.domain.exception.MlRegistryExceptions.MlModelNotFoundException;
import com.plataformadecisao.controlplane.mlregistry.domain.model.MlModel;
import com.plataformadecisao.controlplane.mlregistry.domain.model.MlModelOutboxEvent;
import com.plataformadecisao.controlplane.mlregistry.domain.model.MlModelVersion;
import com.plataformadecisao.controlplane.mlregistry.domain.port.out.MlRegistryPorts.EngineMlBindingRepositoryPort;
import com.plataformadecisao.controlplane.mlregistry.domain.port.out.MlRegistryPorts.MlModelOutboxRepositoryPort;
import com.plataformadecisao.controlplane.mlregistry.domain.port.out.MlRegistryPorts.MlModelRepositoryPort;
import com.plataformadecisao.controlplane.mlregistry.domain.port.out.MlRegistryPorts.MlModelVersionRepositoryPort;
import com.plataformadecisao.controlplane.mlregistry.domain.port.out.MlRegistryPorts.ModelArtifactStoragePort;
import com.plataformadecisao.controlplane.tenant.application.service.TenantContextHolder;
import com.plataformadecisao.core.ml.MlChecksum;
import com.plataformadecisao.core.ml.MlModelFormat;
import com.plataformadecisao.core.ml.MlModelMetadata;
import com.plataformadecisao.core.ml.MlModelStatus;
import com.plataformadecisao.core.ml.onnx.OnnxModelValidator;
import com.plataformadecisao.core.ml.pmml.PmmlModelValidator;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Serviço de aplicação do Model Registry versionado (`PMML` / `ONNX`) (US-028, RN-029).
 */
public class MlModelRegistryService {

    private static final Pattern KEY_PATTERN = Pattern.compile("^[a-z0-9]+(?:-[a-z0-9]+)*$");

    private final MlModelRepositoryPort modelRepo;
    private final MlModelVersionRepositoryPort versionRepo;
    private final ModelArtifactStoragePort storage;
    private final EngineMlBindingRepositoryPort bindingRepo;
    private final MlModelOutboxRepositoryPort outboxRepo;
    private final long maxArtifactBytes;
    private final Clock clock;

    public MlModelRegistryService(
        MlModelRepositoryPort modelRepo,
        MlModelVersionRepositoryPort versionRepo,
        ModelArtifactStoragePort storage,
        EngineMlBindingRepositoryPort bindingRepo,
        MlModelOutboxRepositoryPort outboxRepo,
        long maxArtifactBytes,
        Clock clock
    ) {
        this.modelRepo = modelRepo;
        this.versionRepo = versionRepo;
        this.storage = storage;
        this.bindingRepo = bindingRepo;
        this.outboxRepo = outboxRepo;
        this.maxArtifactBytes = maxArtifactBytes;
        this.clock = clock;
    }

    public record CreateModelCommand(String modelKey, String name, String description, MlModelFormat format) {
    }

    public record DownloadedArtifact(MlModelVersion version, byte[] content) {
    }

    public MlModel createModel(CreateModelCommand cmd, String actor) {
        if (cmd == null || cmd.modelKey() == null || !KEY_PATTERN.matcher(cmd.modelKey().trim()).matches()) {
            throw new InvalidMlArtifactException("modelKey inválido: utilize kebab-case [a-z0-9-].");
        }
        if (cmd.name() == null || cmd.name().isBlank()) {
            throw new InvalidMlArtifactException("Nome do modelo ML é obrigatório.");
        }
        if (cmd.format() == null) {
            throw new InvalidMlArtifactException("Formato do modelo ML (PMML ou ONNX) é obrigatório.");
        }
        String tenantId = TenantContextHolder.currentId();
        String key = cmd.modelKey().trim();
        if (modelRepo.existsByKey(tenantId, key)) {
            throw new MlModelAlreadyExistsException(key);
        }
        Instant now = clock.instant();
        MlModel model = new MlModel(
            null, tenantId, key, cmd.name().trim(),
            cmd.description() == null ? "" : cmd.description().trim(),
            cmd.format(), MlModelStatus.ACTIVE, 0, actor, null, now, now
        );
        return modelRepo.save(model);
    }

    public MlModelVersion uploadVersion(String modelKey, String filename, byte[] bytes, String releaseNotes, String actor) {
        String tenantId = TenantContextHolder.currentId();
        MlModel model = modelRepo.findByKey(tenantId, modelKey)
            .orElseThrow(() -> new MlModelNotFoundException("Modelo ML não encontrado: " + modelKey));

        if (bytes == null || bytes.length == 0) {
            throw new InvalidMlArtifactException("Arquivo do modelo ML vazio.");
        }
        if (bytes.length > maxArtifactBytes) {
            throw new MlArtifactTooLargeException(
                "Artefato excede limite máximo de " + maxArtifactBytes + " bytes (RN-029)."
            );
        }

        int nextVersion = model.latestVersion() + 1;
        String checksum = MlChecksum.computeSha256(bytes);
        MlModelMetadata metadata;
        try {
            metadata = model.format() == MlModelFormat.PMML
                ? PmmlModelValidator.validateAndExtract(modelKey, nextVersion, bytes, checksum)
                : OnnxModelValidator.parseAndValidate(modelKey, nextVersion, bytes, checksum).metadata();
        } catch (IllegalArgumentException ex) {
            throw new InvalidMlArtifactException(ex.getMessage());
        }

        String contentType = model.format() == MlModelFormat.PMML ? "application/xml" : "application/octet-stream";
        String storageName = tenantId + "-" + modelKey + "-v" + nextVersion + "-" + (filename == null ? "model" : filename);
        String storageId = storage.store(storageName, contentType, bytes);

        Instant now = clock.instant();
        MlModelVersion savedVersion = versionRepo.save(new MlModelVersion(
            null, tenantId, modelKey, nextVersion, model.format(), checksum,
            bytes.length, storageId, metadata.inputSchema(), metadata.outputSchema(),
            metadata.algorithmName(), releaseNotes == null ? "" : releaseNotes.trim(),
            actor, now
        ));

        modelRepo.save(new MlModel(
            model.id(), model.tenantId(), model.modelKey(), model.name(), model.description(),
            model.format(), MlModelStatus.ACTIVE, nextVersion, model.createdBy(),
            model.version(), model.createdAt(), now
        ));

        outboxRepo.save(new MlModelOutboxEvent(
            null, tenantId, modelKey, nextVersion, model.format(), checksum,
            bytes.length, "PENDING", 0, now, null
        ));

        return savedVersion;
    }

    public List<MlModel> listModels() {
        return modelRepo.findAllByTenant(TenantContextHolder.currentId());
    }

    public MlModel getModel(String modelKey) {
        return modelRepo.findByKey(TenantContextHolder.currentId(), modelKey)
            .orElseThrow(() -> new MlModelNotFoundException("Modelo ML não encontrado: " + modelKey));
    }

    public List<MlModelVersion> listVersions(String modelKey) {
        String tenantId = TenantContextHolder.currentId();
        getModel(modelKey);
        return versionRepo.findAllByKey(tenantId, modelKey);
    }

    public MlModelVersion getVersion(String modelKey, int versionNumber) {
        return versionRepo.findByKeyAndVersion(TenantContextHolder.currentId(), modelKey, versionNumber)
            .orElseThrow(() -> new MlModelNotFoundException("Versão " + versionNumber + " não encontrada para modelo: " + modelKey));
    }

    public DownloadedArtifact downloadArtifact(String modelKey, int versionNumber) {
        MlModelVersion version = getVersion(modelKey, versionNumber);
        byte[] content = storage.load(version.artifactStorageId());
        if (!MlChecksum.verifySha256(content, version.checksumSha256())) {
            throw new InvalidMlArtifactException("Integridade violada: checksum SHA-256 divergente para " + modelKey + " v" + versionNumber);
        }
        return new DownloadedArtifact(version, content);
    }

    public MlModel deprecateModel(String modelKey) {
        String tenantId = TenantContextHolder.currentId();
        MlModel model = getModel(modelKey);
        if (bindingRepo.isModelInUse(tenantId, modelKey)) {
            throw new MlModelInUseException(modelKey);
        }
        return modelRepo.save(new MlModel(
            model.id(), model.tenantId(), model.modelKey(), model.name(), model.description(),
            model.format(), MlModelStatus.DEPRECATED, model.latestVersion(), model.createdBy(),
            model.version(), model.createdAt(), clock.instant()
        ));
    }
}
