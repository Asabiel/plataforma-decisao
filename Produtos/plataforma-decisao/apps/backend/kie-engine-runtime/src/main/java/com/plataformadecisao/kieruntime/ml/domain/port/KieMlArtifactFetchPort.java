package com.plataformadecisao.kieruntime.ml.domain.port;

import com.plataformadecisao.core.ml.MlModelBinding;
import java.util.List;

public interface KieMlArtifactFetchPort {

    record FetchedArtifact(byte[] content, String checksumSha256) {
    }

    List<MlModelBinding> fetchBindings(String tenantId, String engineKey);

    FetchedArtifact fetchArtifact(String tenantId, String modelKey, int modelVersion);

    KieMlArtifactFetchPort NOOP = new KieMlArtifactFetchPort() {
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
