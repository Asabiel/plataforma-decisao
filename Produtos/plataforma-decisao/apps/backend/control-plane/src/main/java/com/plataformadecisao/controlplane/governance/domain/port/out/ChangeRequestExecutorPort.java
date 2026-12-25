package com.plataformadecisao.controlplane.governance.domain.port.out;

import com.plataformadecisao.controlplane.governance.domain.model.ActorPrincipal;
import com.plataformadecisao.controlplane.governance.domain.model.ChangeRequest;

/**
 * Porta executada atomicamente na aprovação 4-olhos para concluir a publicação ou rollback (US-021, RN-022).
 */
public interface ChangeRequestExecutorPort {

    Integer executeApproved(ChangeRequest request, ActorPrincipal approver, String correlationId);

    boolean isStillFresh(ChangeRequest request);
}
