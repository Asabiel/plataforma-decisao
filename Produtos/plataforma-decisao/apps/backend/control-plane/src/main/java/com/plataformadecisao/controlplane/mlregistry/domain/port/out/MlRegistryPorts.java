package com.plataformadecisao.controlplane.mlregistry.domain.port.out;

import com.plataformadecisao.controlplane.mlregistry.domain.model.MlModel;
import com.plataformadecisao.controlplane.mlregistry.domain.model.MlModelOutboxEvent;
import com.plataformadecisao.controlplane.mlregistry.domain.model.MlModelVersion;
import com.plataformadecisao.core.ml.MlModelBinding;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface MlRegistryPorts {

    interface MlModelRepositoryPort {
        MlModel save(MlModel model);
        Optional<MlModel> findByKey(String tenantId, String modelKey);
        boolean existsByKey(String tenantId, String modelKey);
        List<MlModel> findAllByTenant(String tenantId);
    }

    interface MlModelVersionRepositoryPort {
        MlModelVersion save(MlModelVersion version);
        Optional<MlModelVersion> findByKeyAndVersion(String tenantId, String modelKey, int versionNumber);
        List<MlModelVersion> findAllByKey(String tenantId, String modelKey);
    }

    interface ModelArtifactStoragePort {
        String store(String filename, String contentType, byte[] bytes);
        byte[] load(String storageId);
        void delete(String storageId);
    }

    interface EngineMlBindingRepositoryPort {
        boolean engineExists(String tenantId, String engineType, String engineKey);
        List<MlModelBinding> getBindings(String tenantId, String engineType, String engineKey);
        void saveBindings(String tenantId, String engineType, String engineKey, List<MlModelBinding> bindings, String actor, Instant now);
        boolean isModelInUse(String tenantId, String modelKey);
    }

    interface MlModelOutboxRepositoryPort {
        MlModelOutboxEvent save(MlModelOutboxEvent event);
        List<MlModelOutboxEvent> findPending(int limit);
        void markPublished(String id, Instant now);
        void markFailed(String id, int nextAttempts);
    }

    interface MlModelEventPublisherPort {
        void publish(MlModelOutboxEvent event);
    }
}
