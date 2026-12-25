package com.plataformadecisao.controlplane.kiedmn.adapter.out.persistence;

import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;

/**
 * Repositório Spring Data MongoDB para a coleção dedicada {@code kie_drafts}.
 */
public interface SpringDataKieDmnDraftRepository extends MongoRepository<KieDmnDraftDocument, String> {

    Optional<KieDmnDraftDocument> findByEngineKey(String engineKey);

    Optional<KieDmnDraftDocument> findByTenantIdAndEngineKey(String tenantId, String engineKey);
}
