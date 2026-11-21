package com.plataformadecisao.controlplane.topology.adapter.out.persistence;

import java.util.List;
import org.springframework.data.mongodb.repository.MongoRepository;

/**
 * Repositório Spring Data MongoDB de consulta à coleção {@code runtime_instances}.
 */
public interface SpringDataRuntimeInstanceRepository extends MongoRepository<RuntimeInstanceDocument, String> {

    List<RuntimeInstanceDocument> findByEngineKeyOrderByInstanceIdAsc(String engineKey);
}
