package com.plataformadecisao.controlplane.kiedmn.domain.port.in;

import com.plataformadecisao.controlplane.kiedmn.domain.exception.InvalidKieEngineMetadataException;
import com.plataformadecisao.controlplane.kiedmn.domain.model.PublishedKieVersionsPage;

/**
 * Porta de entrada para consultar o histórico paginado de versões DMN publicadas.
 */
public interface ListPublishedKieVersionsUseCase {

    int MAX_PAGE_SIZE = 100;

    PublishedKieVersionsPage list(ListPublishedKieVersionsQuery query);

    record ListPublishedKieVersionsQuery(
        String engineKey,
        int page,
        int size
    ) {

        public ListPublishedKieVersionsQuery {
            if (page < 0) {
                throw new InvalidKieEngineMetadataException("page", "O parâmetro page deve ser >= 0.");
            }
            if (size < 1 || size > MAX_PAGE_SIZE) {
                throw new InvalidKieEngineMetadataException(
                    "size",
                    "O parâmetro size deve estar entre 1 e %d.".formatted(MAX_PAGE_SIZE)
                );
            }
        }
    }
}
