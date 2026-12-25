package com.plataformadecisao.controlplane.governance.domain.port.out;

import com.plataformadecisao.controlplane.governance.domain.model.ChangeRequest;
import com.plataformadecisao.controlplane.governance.domain.model.ChangeRequestStatus;
import com.plataformadecisao.controlplane.governance.domain.model.ChangeRequestType;
import java.util.List;
import java.util.Optional;

public interface ChangeRequestRepositoryPort {

    ChangeRequest save(ChangeRequest request);

    Optional<ChangeRequest> findById(String id);

    List<ChangeRequest> findPage(
        ChangeRequestStatus status,
        String engineType,
        String engineKey,
        ChangeRequestType type,
        int page,
        int size
    );

    long count(ChangeRequestStatus status, String engineType, String engineKey, ChangeRequestType type);
}
