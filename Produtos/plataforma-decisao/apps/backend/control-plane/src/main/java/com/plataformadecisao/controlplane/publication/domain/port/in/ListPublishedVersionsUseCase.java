package com.plataformadecisao.controlplane.publication.domain.port.in;

import com.plataformadecisao.controlplane.engine.domain.exception.InvalidEngineMetadataException;
import com.plataformadecisao.controlplane.publication.domain.model.PublishedVersionsPage;

/**
 * Porta de entrada para listagem paginada do histórico de versões publicadas de um motor.
 */
public interface ListPublishedVersionsUseCase {

    PublishedVersionsPage list(ListPublishedVersionsQuery query);

    record ListPublishedVersionsQuery(
        String engineKey,
        int page,
        int size
    ) {

        public static final int MAX_PAGE_SIZE = 100;

        public ListPublishedVersionsQuery {
            if (page < 0) {
                throw new InvalidEngineMetadataException("page", "O índice da página deve ser >= 0.");
            }
            if (size < 1 || size > MAX_PAGE_SIZE) {
                throw new InvalidEngineMetadataException(
                    "size",
                    "O tamanho da página deve estar entre 1 e %d.".formatted(MAX_PAGE_SIZE)
                );
            }
        }
    }
}
