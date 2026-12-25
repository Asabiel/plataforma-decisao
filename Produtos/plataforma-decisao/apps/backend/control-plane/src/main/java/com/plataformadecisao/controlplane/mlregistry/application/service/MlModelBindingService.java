package com.plataformadecisao.controlplane.mlregistry.application.service;

import com.plataformadecisao.controlplane.mlregistry.domain.exception.MlRegistryExceptions.InvalidMlBindingException;
import com.plataformadecisao.controlplane.mlregistry.domain.exception.MlRegistryExceptions.MlModelNotFoundException;
import com.plataformadecisao.controlplane.mlregistry.domain.model.MlModelVersion;
import com.plataformadecisao.controlplane.mlregistry.domain.port.out.MlRegistryPorts.EngineMlBindingRepositoryPort;
import com.plataformadecisao.controlplane.mlregistry.domain.port.out.MlRegistryPorts.MlModelVersionRepositoryPort;
import com.plataformadecisao.controlplane.tenant.application.service.TenantContextHolder;
import com.plataformadecisao.core.ml.MlBindingValidator;
import com.plataformadecisao.core.ml.MlFieldSchema;
import com.plataformadecisao.core.ml.MlModelBinding;
import java.time.Clock;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Gerencia vínculos de modelos ML (`PMML`/`ONNX`) a motores `NATIVE` e `APACHE_KIE_DMN` (US-028, RN-013, RN-029).
 */
public class MlModelBindingService {

    private final EngineMlBindingRepositoryPort bindingRepo;
    private final MlModelVersionRepositoryPort versionRepo;
    private final Clock clock;

    public MlModelBindingService(
        EngineMlBindingRepositoryPort bindingRepo,
        MlModelVersionRepositoryPort versionRepo,
        Clock clock
    ) {
        this.bindingRepo = bindingRepo;
        this.versionRepo = versionRepo;
        this.clock = clock;
    }

    public List<MlModelBinding> getBindings(String engineType, String engineKey) {
        String tenantId = TenantContextHolder.currentId();
        if (!bindingRepo.engineExists(tenantId, engineType, engineKey)) {
            throw new MlModelNotFoundException("Motor não encontrado: " + engineKey);
        }
        return bindingRepo.getBindings(tenantId, engineType, engineKey);
    }

    public List<MlModelBinding> saveBindings(String engineType, String engineKey, List<MlModelBinding> bindings, String actor) {
        String tenantId = TenantContextHolder.currentId();
        if (!bindingRepo.engineExists(tenantId, engineType, engineKey)) {
            throw new MlModelNotFoundException("Motor não encontrado: " + engineKey);
        }
        List<MlModelBinding> safe = bindings == null ? List.of() : bindings;
        try {
            MlBindingValidator.validateBindings(engineType, safe);
        } catch (IllegalArgumentException ex) {
            throw new InvalidMlBindingException(ex.getMessage());
        }

        for (MlModelBinding binding : safe) {
            MlModelVersion version = versionRepo.findByKeyAndVersion(tenantId, binding.modelKey(), binding.modelVersion())
                .orElseThrow(() -> new MlModelNotFoundException(
                    "Modelo ML '" + binding.modelKey() + "' versão " + binding.modelVersion() + " não encontrado no tenant."
                ));
            if (version.format() != binding.format()) {
                throw new InvalidMlBindingException(
                    "Formato divergente para '" + binding.modelKey() + "': esperado " + version.format()
                );
            }
            Set<String> modelInputs = version.inputSchema().stream().map(MlFieldSchema::name).collect(Collectors.toSet());
            for (String modelInputField : binding.inputMapping().values()) {
                if (!modelInputs.isEmpty() && !modelInputs.contains(modelInputField)) {
                    throw new InvalidMlBindingException(
                        "Campo de entrada '" + modelInputField + "' inexistente no modelo '" + binding.modelKey() + "'."
                    );
                }
            }
            Set<String> modelOutputs = version.outputSchema().stream().map(MlFieldSchema::name).collect(Collectors.toSet());
            for (String modelOutputField : binding.outputMapping().keySet()) {
                if (!modelOutputs.isEmpty() && !modelOutputs.contains(modelOutputField)) {
                    throw new InvalidMlBindingException(
                        "Campo de saída '" + modelOutputField + "' inexistente no modelo '" + binding.modelKey() + "'."
                    );
                }
            }
        }

        bindingRepo.saveBindings(tenantId, engineType, engineKey, safe, actor, clock.instant());
        return safe;
    }
}
