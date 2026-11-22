package com.plataformadecisao.controlplane.kiedmn.domain.port.in;

import com.plataformadecisao.controlplane.kiedmn.domain.exception.InvalidKieEngineMetadataException;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieEnginePage;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieEngineSortField;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieSortDirection;

/**
 * Porta de entrada para listagem paginada e filtrada de motores Apache KIE DMN.
 */
public interface ListKieEnginesUseCase {

    KieEnginePage list(ListKieEnginesQuery query);

    record ListKieEnginesQuery(
        int page,
        int size,
        KieEngineSortField sortField,
        KieSortDirection sortDirection,
        String search
    ) {

        public static final int MAX_PAGE_SIZE = 100;
        public static final int MAX_SEARCH_LENGTH = 100;

        public ListKieEnginesQuery {
            if (page < 0) {
                throw new InvalidKieEngineMetadataException("page", "O índice da página deve ser >= 0.");
            }
            if (size < 1 || size > MAX_PAGE_SIZE) {
                throw new InvalidKieEngineMetadataException(
                    "size",
                    "O tamanho da página deve estar entre 1 e %d.".formatted(MAX_PAGE_SIZE)
                );
            }
            sortField = sortField == null ? KieEngineSortField.CREATED_AT : sortField;
            sortDirection = sortDirection == null ? KieSortDirection.DESC : sortDirection;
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
                throw new InvalidKieEngineMetadataException(
                    "search",
                    "Termo de busca não pode exceder %d caracteres.".formatted(MAX_SEARCH_LENGTH)
                );
            }
            return trimmed;
        }
    }
}
