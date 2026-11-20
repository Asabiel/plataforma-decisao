package com.plataformadecisao.controlplane.engine.domain.port.in;

import com.plataformadecisao.controlplane.engine.domain.exception.InvalidEngineMetadataException;
import com.plataformadecisao.controlplane.engine.domain.model.EnginePage;
import com.plataformadecisao.controlplane.engine.domain.model.EngineSortField;
import com.plataformadecisao.controlplane.engine.domain.model.SortDirection;

/**
 * Porta de entrada para listagem paginada e filtrada de motores de decisão.
 */
public interface ListEnginesUseCase {

    EnginePage list(ListEnginesQuery query);

    record ListEnginesQuery(
        int page,
        int size,
        EngineSortField sortField,
        SortDirection sortDirection,
        String search
    ) {

        public static final int MAX_PAGE_SIZE = 100;
        public static final int MAX_SEARCH_LENGTH = 100;

        public ListEnginesQuery {
            if (page < 0) {
                throw new InvalidEngineMetadataException("page", "O índice da página deve ser >= 0.");
            }
            if (size < 1 || size > MAX_PAGE_SIZE) {
                throw new InvalidEngineMetadataException(
                    "size",
                    "O tamanho da página deve estar entre 1 e %d.".formatted(MAX_PAGE_SIZE)
                );
            }
            sortField = sortField == null ? EngineSortField.CREATED_AT : sortField;
            sortDirection = sortDirection == null ? SortDirection.DESC : sortDirection;
            search = normalizeSearch(search);
        }

        private static String normalizeSearch(String rawSearch) {
            if (rawSearch == null) {
                return null;
            }
            String trimmed = rawSearch.trim();
            if (trimmed.isEmpty()) {
                return null;
            }
            if (trimmed.length() > MAX_SEARCH_LENGTH) {
                throw new InvalidEngineMetadataException(
                    "search",
                    "Termo de busca não pode exceder %d caracteres.".formatted(MAX_SEARCH_LENGTH)
                );
            }
            return trimmed;
        }
    }
}
