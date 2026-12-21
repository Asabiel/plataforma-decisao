package com.plataformadecisao.controlplane.kiedmn.domain.port.out;

import com.plataformadecisao.controlplane.kiedmn.domain.model.KieIdempotencyRecord;
import java.util.Optional;

/**
 * Porta de saída para registro TTL de idempotência na publicação DMN ({@code kie_idempotency_keys}).
 */
public interface KieIdempotencyStorePort {

    Optional<KieIdempotencyRecord> findById(String id);

    void saveIfAbsent(KieIdempotencyRecord record);
}
