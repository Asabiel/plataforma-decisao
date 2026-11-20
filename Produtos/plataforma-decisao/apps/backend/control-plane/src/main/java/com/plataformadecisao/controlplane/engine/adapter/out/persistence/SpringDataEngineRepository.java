package com.plataformadecisao.controlplane.engine.adapter.out.persistence;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

/**
 * Repositório Spring Data MongoDB para a coleção {@code engines}.
 */
public interface SpringDataEngineRepository extends MongoRepository<EngineDocument, String> {

    boolean existsByEngineKey(String engineKey);

    Optional<EngineDocument> findByEngineKey(String engineKey);

    Page<EngineDocument> findByEngineKeyContainingIgnoreCaseOrNameContainingIgnoreCase(
        String engineKeyTerm,
        String nameTerm,
        Pageable pageable
    );
}
