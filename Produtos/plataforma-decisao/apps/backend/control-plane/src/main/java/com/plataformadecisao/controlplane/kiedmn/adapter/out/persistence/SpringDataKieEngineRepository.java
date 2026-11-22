package com.plataformadecisao.controlplane.kiedmn.adapter.out.persistence;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

/**
 * Repositório Spring Data MongoDB para a coleção dedicada {@code kie_engines}.
 */
public interface SpringDataKieEngineRepository extends MongoRepository<KieEngineDocument, String> {

    boolean existsByEngineKey(String engineKey);

    Optional<KieEngineDocument> findByEngineKey(String engineKey);

    Page<KieEngineDocument>
        findByEngineKeyContainingIgnoreCaseOrNameContainingIgnoreCaseOrDescriptionContainingIgnoreCaseOrModelNameContainingIgnoreCase(
            String engineKeyTerm,
            String nameTerm,
            String descriptionTerm,
            String modelNameTerm,
            Pageable pageable
        );
}
