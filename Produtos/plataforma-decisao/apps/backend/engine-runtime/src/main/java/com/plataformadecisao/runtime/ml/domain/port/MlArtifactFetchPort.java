package com.plataformadecisao.runtime.ml.domain.port;

import com.plataformadecisao.core.ml.MlModelBinding;
import java.util.List;

public interface MlArtifactFetchPort {

    record FetchedArtifact(byte[] content, String checksumSha256) {
    }

    List<MlModelBinding> fetchBindings(String tenantId, String engineKey);

    FetchedArtifact fetchArtifact(String tenantId, String modelKey, int modelVersion);

    MlArtifactFetchPort NOOP = new MlArtifactFetchPort() {
        @Override
        public List<MlModelBinding> fetchBindings(String tenantId, String engineKey) {
            return List.of();
        }

        @Override
        public FetchedArtifact fetchArtifact(String tenantId, String modelKey, int modelVersion) {
            return null;
        }
    };
}
