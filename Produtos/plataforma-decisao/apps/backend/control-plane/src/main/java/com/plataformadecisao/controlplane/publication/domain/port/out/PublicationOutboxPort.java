package com.plataformadecisao.controlplane.publication.domain.port.out;

import com.plataformadecisao.controlplane.publication.domain.model.RuleSnapshot;
import java.time.Instant;
import java.util.List;

/**
 * Porta dedicada à atualização do Embedded Outbox em {@code rule_snapshots} sem alterar o conteúdo do snapshot.
 */
public interface PublicationOutboxPort {

    List<RuleSnapshot> findPendingForRelay(Instant retryBefore, int limit);

    long countPending();

    void markDispatchSent(String snapshotId, int nextAttempts, Instant attemptAt);

    void markDispatchFailedAttempt(String snapshotId, int nextAttempts, Instant attemptAt, String error, int maxAttempts);
}
