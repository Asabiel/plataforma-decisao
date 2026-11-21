package com.plataformadecisao.controlplane.publication.domain.port.out;

import com.plataformadecisao.controlplane.publication.domain.model.IdempotencyRecord;
import java.util.Optional;

/**
 * Porta de armazenamento temporário de chaves de idempotência para publicação (TTL 24h).
 */
public interface IdempotencyStorePort {

    Optional<IdempotencyRecord> findById(String id);

    boolean saveIfAbsent(IdempotencyRecord record);
}
