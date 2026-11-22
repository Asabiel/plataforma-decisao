package com.plataformadecisao.controlplane.kiedmn.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.plataformadecisao.controlplane.kiedmn.domain.exception.InvalidKieEngineMetadataException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieEngineAlreadyExistsException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieEngineConcurrencyException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieEngineNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.model.EngineType;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieEngine;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieEnginePage;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieEngineSortField;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieSortDirection;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.CreateKieEngineUseCase.CreateKieEngineCommand;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.ListKieEnginesUseCase.ListKieEnginesQuery;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.UpdateKieEngineUseCase.UpdateKieEngineCommand;
import com.plataformadecisao.controlplane.kiedmn.domain.port.out.KieEngineRepositoryPort;
import com.plataformadecisao.core.engine.EngineKey;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class KieEngineManagementServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-11-21T19:00:00Z");
    private static final EngineKey KEY = new EngineKey("credito-dmn");
    private static final String NAMESPACE = "https://plataforma-decisao.local/dmn/credito-dmn";

    private KieEngineRepositoryPort repositoryPort;
    private KieEngineManagementService service;

    @BeforeEach
    void setUp() {
        repositoryPort = mock(KieEngineRepositoryPort.class);
        service = new KieEngineManagementService(
            repositoryPort,
            Clock.fixed(FIXED_NOW, ZoneOffset.UTC),
            () -> "kie-uuid-1"
        );
    }

    @Test
    @DisplayName("Deve rejeitar dependências nulas no construtor")
    void deveRejeitarDependenciasNulas() {
        Clock clock = Clock.systemUTC();
        assertThatThrownBy(() -> new KieEngineManagementService(null, clock, () -> "id"))
            .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new KieEngineManagementService(repositoryPort, null, () -> "id"))
            .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new KieEngineManagementService(repositoryPort, clock, null))
            .isInstanceOf(NullPointerException.class);
    }

    @Test
    @DisplayName("Deve cadastrar motor DMN definindo engineType APACHE_KIE_DMN e timestamps do Clock")
    void deveCadastrarMotorDmn() {
        CreateKieEngineCommand cmd = new CreateKieEngineCommand(
            KEY, "Crédito DMN", "Score padrão", NAMESPACE, "CreditoPF"
        );
        when(repositoryPort.existsByEngineKey(KEY)).thenReturn(false);
        when(repositoryPort.save(any())).thenAnswer(inv -> inv.getArgument(0));

        KieEngine created = service.create(cmd);

        assertThat(created.id()).isEqualTo("kie-uuid-1");
        assertThat(created.engineKey()).isEqualTo(KEY);
        assertThat(created.engineType()).isEqualTo(EngineType.APACHE_KIE_DMN);
        assertThat(created.name()).isEqualTo("Crédito DMN");
        assertThat(created.modelNamespace()).isEqualTo(NAMESPACE);
        assertThat(created.modelName()).isEqualTo("CreditoPF");
        assertThat(created.createdAt()).isEqualTo(FIXED_NOW);
        verify(repositoryPort).save(created);
    }

    @Test
    @DisplayName("Deve rejeitar criação nula ou com engineKey duplicado (RN-001)")
    void deveRejeitarDuplicidadeOuComandoNulo() {
        assertThatThrownBy(() -> service.create(null))
            .isInstanceOf(InvalidKieEngineMetadataException.class)
            .extracting("field")
            .isEqualTo("command");

        CreateKieEngineCommand cmd = new CreateKieEngineCommand(KEY, "Nome", null, NAMESPACE, "CreditoPF");
        when(repositoryPort.existsByEngineKey(KEY)).thenReturn(true);

        assertThatThrownBy(() -> service.create(cmd))
            .isInstanceOf(KieEngineAlreadyExistsException.class)
            .extracting("code")
            .isEqualTo("KIE_ENGINE_ALREADY_EXISTS");
        verify(repositoryPort, never()).save(any());
    }

    @Test
    @DisplayName("Deve listar motores paginados e rejeitar query nula")
    void deveListarMotoresDmn() {
        ListKieEnginesQuery query = new ListKieEnginesQuery(0, 10, KieEngineSortField.NAME, KieSortDirection.ASC, "cred");
        KieEngine item = KieEngine.createNew("id-1", KEY, "Crédito DMN", null, NAMESPACE, "CreditoPF", FIXED_NOW);
        KieEnginePage page = new KieEnginePage(List.of(item), 0, 10, 1, 1);
        when(repositoryPort.findAll(query)).thenReturn(page);

        KieEnginePage result = service.list(query);

        assertThat(result).isEqualTo(page);
        assertThatThrownBy(() -> service.list(null))
            .isInstanceOf(InvalidKieEngineMetadataException.class)
            .extracting("field")
            .isEqualTo("query");
    }

    @Test
    @DisplayName("Deve buscar por key e lançar KieEngineNotFoundException quando ausente")
    void deveBuscarOuLancarNotFound() {
        KieEngine existing = KieEngine.createNew("id-1", KEY, "Crédito DMN", null, NAMESPACE, "CreditoPF", FIXED_NOW);
        when(repositoryPort.findByEngineKey(KEY)).thenReturn(Optional.of(existing));

        assertThat(service.getByKey(KEY)).isEqualTo(existing);

        EngineKey missing = new EngineKey("inexistente-dmn");
        when(repositoryPort.findByEngineKey(missing)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getByKey(missing))
            .isInstanceOf(KieEngineNotFoundException.class)
            .extracting("code")
            .isEqualTo("KIE_ENGINE_NOT_FOUND");

        assertThatThrownBy(() -> service.getByKey(null))
            .isInstanceOf(InvalidKieEngineMetadataException.class)
            .extracting("field")
            .isEqualTo("engineKey");
    }

    @Test
    @DisplayName("Deve atualizar metadados DMN mantendo engineKey e validando version")
    void deveAtualizarMetadadosDmn() {
        KieEngine existing = new KieEngine(
            "id-1", KEY, EngineType.APACHE_KIE_DMN,
            "Crédito v1", "desc", NAMESPACE, "CreditoPF", null, 0L, FIXED_NOW, FIXED_NOW
        );
        when(repositoryPort.findByEngineKey(KEY)).thenReturn(Optional.of(existing));
        when(repositoryPort.save(any())).thenAnswer(inv -> inv.getArgument(0));

        UpdateKieEngineCommand updateCmd = new UpdateKieEngineCommand(
            KEY, "Crédito v2", "nova desc", "https://plataforma-decisao.local/dmn/v2", "CreditoPJ", 0L
        );
        KieEngine updated = service.update(updateCmd);

        assertThat(updated.name()).isEqualTo("Crédito v2");
        assertThat(updated.modelName()).isEqualTo("CreditoPJ");
        assertThat(updated.engineType()).isEqualTo(EngineType.APACHE_KIE_DMN);
        verify(repositoryPort).save(updated);

        UpdateKieEngineCommand staleCmd = new UpdateKieEngineCommand(
            KEY, "Crédito stale", null, NAMESPACE, "CreditoPF", 9L
        );
        assertThatThrownBy(() -> service.update(staleCmd))
            .isInstanceOf(KieEngineConcurrencyException.class)
            .extracting("code")
            .isEqualTo("KIE_ENGINE_CONCURRENCY_CONFLICT");

        assertThatThrownBy(() -> service.update(null))
            .isInstanceOf(InvalidKieEngineMetadataException.class)
            .extracting("field")
            .isEqualTo("command");
    }
}
