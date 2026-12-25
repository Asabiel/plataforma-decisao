package com.plataformadecisao.controlplane.governance.domain.port.out;

import com.plataformadecisao.controlplane.governance.domain.model.ChangeRequest;

public interface GovernanceMetricsPort {

    void recordChangeRequest(ChangeRequest request);
}
