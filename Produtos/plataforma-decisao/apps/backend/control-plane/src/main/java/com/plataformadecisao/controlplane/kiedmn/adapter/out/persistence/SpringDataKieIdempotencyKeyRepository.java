package com.plataformadecisao.controlplane.kiedmn.adapter.out.persistence;

import org.springframework.data.mongodb.repository.MongoRepository;

/**
 * Repositório Spring Data MongoDB para {@code kie_idempotency_keys}.
 */
public interface SpringDataKieIdempotencyKeyRepository extends MongoRepository<KieIdempotencyKeyDocument, String> {
}
