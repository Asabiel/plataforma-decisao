package com.plataformadecisao.controlplane.kiedmn.adapter.out.persistence;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.data.mongodb.repository.Query;

/**
 * Repositório Spring Data MongoDB para a coleção imutável {@code kie_snapshots}.
 */
public interface SpringDataKieDmnSnapshotRepository extends MongoRepository<KieDmnSnapshotDocument, String> {

    Optional<KieDmnSnapshotDocument> findTopByEngineKeyOrderByVersionNumberDesc(String engineKey);

    Optional<KieDmnSnapshotDocument> findByEngineKeyAndVersionNumber(String engineKey, int versionNumber);

    @Query(value = "{'engineKey': ?0}", fields = "{'dmnXml': 0}")
    Page<KieDmnSnapshotDocument> findSummariesByEngineKeyOrderByVersionNumberDesc(String engineKey, Pageable pageable);

    Optional<KieDmnSnapshotDocument> findTopByTenantIdAndEngineKeyOrderByVersionNumberDesc(String tenantId, String engineKey);

    Optional<KieDmnSnapshotDocument> findByTenantIdAndEngineKeyAndVersionNumber(String tenantId, String engineKey, int versionNumber);

    @Query(value = "{'tenantId': ?0, 'engineKey': ?1}", fields = "{'dmnXml': 0}")
    Page<KieDmnSnapshotDocument> findSummariesByTenantIdAndEngineKeyOrderByVersionNumberDesc(String tenantId, String engineKey, Pageable pageable);
}
