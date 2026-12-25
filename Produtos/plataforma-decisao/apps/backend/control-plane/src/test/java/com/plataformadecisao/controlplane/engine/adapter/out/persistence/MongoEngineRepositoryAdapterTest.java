package com.plataformadecisao.controlplane.engine.adapter.out.persistence;

import static com.plataformadecisao.controlplane.engine.EngineFixtures.ENGINE_KEY;
import static com.plataformadecisao.controlplane.engine.EngineFixtures.persistedEngine;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.plataformadecisao.controlplane.engine.domain.exception.EngineAlreadyExistsException;
import com.plataformadecisao.controlplane.engine.domain.exception.EngineConcurrencyException;
import com.plataformadecisao.controlplane.engine.domain.model.DecisionEngine;
import com.plataformadecisao.controlplane.engine.domain.model.EnginePage;
import com.plataformadecisao.controlplane.engine.domain.model.EngineSortField;
import com.plataformadecisao.controlplane.engine.domain.model.SortDirection;
import com.plataformadecisao.controlplane.engine.domain.port.in.ListEnginesUseCase.ListEnginesQuery;
import com.plataformadecisao.core.engine.EngineKey;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

class MongoEngineRepositoryAdapterTest {

    private static final EngineKey KEY = new EngineKey(ENGINE_KEY);

    private SpringDataEngineRepository springRepository;
    private EnginePersistenceMapper mapper;
    private MongoEngineRepositoryAdapter adapter;

    @BeforeEach
    void setUp() {
        springRepository = mock(SpringDataEngineRepository.class);
        mapper = new EnginePersistenceMapper();
        adapter = new MongoEngineRepositoryAdapter(springRepository, mapper);
    }

    @Test
    void shouldDelegateExistenceCheckUsingRawKey() {
        when(springRepository.existsByTenantIdAndEngineKey("default", ENGINE_KEY)).thenReturn(true);

        assertThat(adapter.existsByEngineKey(KEY)).isTrue();
        assertThat(adapter.existsByEngineKey(new EngineKey("outro-motor"))).isFalse();
    }

    @Test
    void shouldRoundTripAllAttributesOnSave() {
        DecisionEngine engine = persistedEngine(3L, 2);
        when(springRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        DecisionEngine saved = adapter.save(engine);

        ArgumentCaptor<EngineDocument> captor = ArgumentCaptor.forClass(EngineDocument.class);
        verify(springRepository).save(captor.capture());
        EngineDocument document = captor.getValue();
        assertThat(document.getEngineKey()).isEqualTo(ENGINE_KEY);
        assertThat(document.getInputFields()).extracting(EngineDocument.InputFieldSubdocument::getType)
            .containsExactly("NUMBER", "STRING", "BOOLEAN", "LIST");
        assertThat(document.getInputFields().get(0).isRequired()).isTrue();
        assertThat(document.getOutputFields()).hasSize(2);
        assertThat(document.getVersion()).isEqualTo(3L);
        assertThat(saved).isEqualTo(engine);
    }

    @Test
    void shouldMapDocumentWithoutFieldListsAsInvalidContract() {
        EngineDocument document = mapper.toDocument(persistedEngine(0L, null));
        document.setInputFields(null);

        assertThatThrownBy(() -> mapper.toDomain(document))
            .hasMessageContaining("RN-002");
    }

    @Test
    void shouldTranslateDuplicateKeyToRuleViolation() {
        when(springRepository.save(any())).thenThrow(new DuplicateKeyException("E11000"));

        assertThatThrownBy(() -> adapter.save(persistedEngine(null, null)))
            .isInstanceOf(EngineAlreadyExistsException.class)
            .hasMessageContaining(ENGINE_KEY);
    }

    @Test
    void shouldTranslateOptimisticLockFailure() {
        when(springRepository.save(any())).thenThrow(new OptimisticLockingFailureException("stale"));

        assertThatThrownBy(() -> adapter.save(persistedEngine(0L, null)))
            .isInstanceOf(EngineConcurrencyException.class)
            .satisfies(ex -> assertThat(((EngineConcurrencyException) ex).getCode())
                .isEqualTo("OPTIMISTIC_LOCK_CONFLICT"));
    }

    @Test
    void shouldFindByKeyOrReturnEmpty() {
        EngineDocument document = mapper.toDocument(persistedEngine(0L, null));
        when(springRepository.findByTenantIdAndEngineKey("default", ENGINE_KEY)).thenReturn(Optional.of(document));
        when(springRepository.findByTenantIdAndEngineKey("default", "inexistente")).thenReturn(Optional.empty());

        assertThat(adapter.findByEngineKey(KEY)).contains(persistedEngine(0L, null));
        assertThat(adapter.findByEngineKey(new EngineKey("inexistente"))).isEmpty();
    }

    @Test
    void shouldListWithoutSearchUsingAscendingSort() {
        ListEnginesQuery query = new ListEnginesQuery(1, 10, EngineSortField.NAME, SortDirection.ASC, null);
        EngineDocument document = mapper.toDocument(persistedEngine(0L, null));
        when(springRepository.findByTenantId(eq("default"), any(Pageable.class)))
            .thenReturn(new PageImpl<>(List.of(document), PageRequest.of(1, 10), 11));

        EnginePage page = adapter.findAll(query);

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(springRepository).findByTenantId(eq("default"), captor.capture());
        assertThat(captor.getValue().getPageNumber()).isEqualTo(1);
        assertThat(captor.getValue().getPageSize()).isEqualTo(10);
        assertThat(captor.getValue().getSort()).isEqualTo(Sort.by(Sort.Direction.ASC, "name"));
        assertThat(page.items()).containsExactly(persistedEngine(0L, null));
        assertThat(page.page()).isEqualTo(1);
        assertThat(page.size()).isEqualTo(10);
        assertThat(page.totalElements()).isEqualTo(11);
        assertThat(page.totalPages()).isEqualTo(2);
    }

    @Test
    void shouldListWithSearchUsingDescendingSort() {
        ListEnginesQuery query = new ListEnginesQuery(0, 20, null, null, "cred");
        when(springRepository.findByTenantIdAndEngineKeyContainingIgnoreCaseOrTenantIdAndNameContainingIgnoreCase(
            eq("default"), eq("cred"), eq("default"), eq("cred"), any(Pageable.class)))
            .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        EnginePage page = adapter.findAll(query);

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(springRepository).findByTenantIdAndEngineKeyContainingIgnoreCaseOrTenantIdAndNameContainingIgnoreCase(
            eq("default"), eq("cred"), eq("default"), eq("cred"), captor.capture());
        verify(springRepository, never()).findByTenantId(eq("default"), any(Pageable.class));
        assertThat(captor.getValue().getSort()).isEqualTo(Sort.by(Sort.Direction.DESC, "createdAt"));
        assertThat(page.items()).isEmpty();
        assertThat(page.totalElements()).isZero();
    }
}
