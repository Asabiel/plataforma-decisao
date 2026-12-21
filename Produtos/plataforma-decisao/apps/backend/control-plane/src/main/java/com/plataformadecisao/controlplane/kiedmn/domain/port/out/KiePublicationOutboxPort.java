package com.plataformadecisao.controlplane.kiedmn.domain.port.out;

import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnSnapshot;
import java.time.Instant;
import java.util.List;

/**
 * Porta de saída para gerenciamento de Embedded Outbox em {@code kie_snapshots}.
 */
public interface KiePublicationOutboxPort {

    List<KieDmnSnapshot> findPendingForRelay(Instant retryBefore, int limit);

    long countPending();

    void markDispatchSent(String snapshotId, int nextAttempts, Instant attemptAt);

    void markDispatchFailedAttempt(String snapshotId, int nextAttempts, Instant attemptAt, String error, int maxAttempts);
}
