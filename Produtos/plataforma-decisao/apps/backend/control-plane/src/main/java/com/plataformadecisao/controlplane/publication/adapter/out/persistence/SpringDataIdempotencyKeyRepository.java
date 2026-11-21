package com.plataformadecisao.controlplane.publication.adapter.out.persistence;

import org.springframework.data.mongodb.repository.MongoRepository;

/**
 * Repositório Spring Data MongoDB para a coleção {@code idempotency_keys}.
 */
public interface SpringDataIdempotencyKeyRepository extends MongoRepository<IdempotencyKeyDocument, String> {
}
