package com.plataformadecisao.controlplane.publication.adapter.out.persistence;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

/**
 * Repositório Spring Data MongoDB para a coleção imutável {@code rule_snapshots}.
 */
public interface SpringDataRuleSnapshotRepository extends MongoRepository<RuleSnapshotDocument, String> {

    Optional<RuleSnapshotDocument> findTopByEngineKeyOrderByVersionNumberDesc(String engineKey);

    Optional<RuleSnapshotDocument> findByEngineKeyAndVersionNumber(String engineKey, int versionNumber);

    Page<RuleSnapshotDocument> findByEngineKeyOrderByVersionNumberDesc(String engineKey, Pageable pageable);

    Optional<RuleSnapshotDocument> findTopByTenantIdAndEngineKeyOrderByVersionNumberDesc(String tenantId, String engineKey);

    Optional<RuleSnapshotDocument> findByTenantIdAndEngineKeyAndVersionNumber(String tenantId, String engineKey, int versionNumber);

    Page<RuleSnapshotDocument> findByTenantIdAndEngineKeyOrderByVersionNumberDesc(String tenantId, String engineKey, Pageable pageable);
}
