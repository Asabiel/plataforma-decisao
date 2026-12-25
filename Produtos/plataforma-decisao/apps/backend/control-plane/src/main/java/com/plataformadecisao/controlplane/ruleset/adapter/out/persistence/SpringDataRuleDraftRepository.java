package com.plataformadecisao.controlplane.ruleset.adapter.out.persistence;

import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;

/**
 * Repositório Spring Data MongoDB para {@link RuleDraftDocument}.
 */
public interface SpringDataRuleDraftRepository extends MongoRepository<RuleDraftDocument, String> {

    Optional<RuleDraftDocument> findByEngineKey(String engineKey);

    Optional<RuleDraftDocument> findByTenantIdAndEngineKey(String tenantId, String engineKey);
}
