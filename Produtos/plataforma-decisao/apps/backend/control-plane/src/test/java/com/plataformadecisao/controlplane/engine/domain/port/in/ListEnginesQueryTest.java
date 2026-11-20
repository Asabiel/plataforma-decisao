package com.plataformadecisao.controlplane.engine.domain.port.in;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.plataformadecisao.controlplane.engine.domain.exception.InvalidEngineMetadataException;
import com.plataformadecisao.controlplane.engine.domain.model.EngineSortField;
import com.plataformadecisao.controlplane.engine.domain.model.SortDirection;
import com.plataformadecisao.controlplane.engine.domain.port.in.ListEnginesUseCase.ListEnginesQuery;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class ListEnginesQueryTest {

    @ParameterizedTest(name = "CT-09: page={0}, size={1} deve ser aceito")
    @CsvSource({"0,1", "0,100", "5,20"})
    void shouldAcceptValidPagingBoundaries(int page, int size) {
        ListEnginesQuery query = new ListEnginesQuery(page, size, EngineSortField.NAME, SortDirection.ASC, null);

        assertThat(query.page()).isEqualTo(page);
        assertThat(query.size()).isEqualTo(size);
        assertThat(query.sortField()).isEqualTo(EngineSortField.NAME);
        assertThat(query.sortDirection()).isEqualTo(SortDirection.ASC);
    }

    @ParameterizedTest(name = "CT-09: page={0}, size={1} deve ser recusado no campo {2}")
    @CsvSource({"-1,20,page", "0,0,size", "0,101,size"})
    void shouldRejectInvalidPaging(int page, int size, String expectedField) {
        assertThatThrownBy(() -> new ListEnginesQuery(page, size, null, null, null))
            .isInstanceOf(InvalidEngineMetadataException.class)
            .satisfies(ex -> {
                InvalidEngineMetadataException err = (InvalidEngineMetadataException) ex;
                assertThat(err.getField()).isEqualTo(expectedField);
                assertThat(err.getCode()).isEqualTo("VALIDATION_ERROR");
            });
    }

    @Test
    @DisplayName("Deve aplicar ordenação padrão createdAt DESC quando não informada")
    void shouldApplyDefaultSorting() {
        ListEnginesQuery query = new ListEnginesQuery(0, 20, null, null, null);

        assertThat(query.sortField()).isEqualTo(EngineSortField.CREATED_AT);
        assertThat(query.sortDirection()).isEqualTo(SortDirection.DESC);
        assertThat(query.search()).isNull();
    }

    @ParameterizedTest(name = "Busca em branco [{0}] deve virar nulo")
    @ValueSource(strings = {"", "   "})
    void shouldNormalizeBlankSearch(String blank) {
        assertThat(new ListEnginesQuery(0, 20, null, null, blank).search()).isNull();
    }

    @Test
    void shouldTrimSearchAndAcceptExactly100Characters() {
        assertThat(new ListEnginesQuery(0, 20, null, null, "  credito  ").search()).isEqualTo("credito");
        assertThat(new ListEnginesQuery(0, 20, null, null, "s".repeat(100)).search()).hasSize(100);
    }

    @Test
    void shouldRejectSearchAbove100Characters() {
        assertThatThrownBy(() -> new ListEnginesQuery(0, 20, null, null, "s".repeat(101)))
            .isInstanceOf(InvalidEngineMetadataException.class)
            .satisfies(ex -> assertThat(((InvalidEngineMetadataException) ex).getField()).isEqualTo("search"));
    }
}
