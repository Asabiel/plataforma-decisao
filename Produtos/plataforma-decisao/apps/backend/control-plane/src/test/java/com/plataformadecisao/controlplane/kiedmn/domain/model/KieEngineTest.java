package com.plataformadecisao.controlplane.kiedmn.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.plataformadecisao.controlplane.kiedmn.domain.exception.InvalidKieEngineMetadataException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieEngineConcurrencyException;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.CreateKieEngineUseCase.CreateKieEngineCommand;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.ListKieEnginesUseCase.ListKieEnginesQuery;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.UpdateKieEngineUseCase.UpdateKieEngineCommand;
import com.plataformadecisao.core.engine.EngineKey;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class KieEngineTest {

    private static final Instant NOW = Instant.parse("2026-11-21T19:00:00Z");
    private static final EngineKey KEY = new EngineKey("credito-dmn");
    private static final String NAMESPACE = "https://plataforma-decisao.local/dmn/credito-dmn";

    @Test
    @DisplayName("Deve criar agregado KieEngine normalizando nome, descrição, namespace e modelName")
    void deveCriarAgregadoNormalizado() {
        KieEngine engine = KieEngine.createNew(
            " id-1 ",
            KEY,
            "  Avaliação de Crédito  ",
            "   ",
            "  urn:plataforma:dmn:credito  ",
            "  CreditoPF  ",
            NOW
        );

        assertThat(engine.id()).isEqualTo("id-1");
        assertThat(engine.engineKey()).isEqualTo(KEY);
        assertThat(engine.engineType()).isEqualTo(EngineType.APACHE_KIE_DMN);
        assertThat(engine.name()).isEqualTo("Avaliação de Crédito");
        assertThat(engine.description()).isNull();
        assertThat(engine.modelNamespace()).isEqualTo("urn:plataforma:dmn:credito");
        assertThat(engine.modelName()).isEqualTo("CreditoPF");
        assertThat(engine.latestPublishedVersion()).isNull();
        assertThat(engine.version()).isNull();
        assertThat(engine.createdAt()).isEqualTo(NOW);
        assertThat(engine.updatedAt()).isEqualTo(NOW);
    }

    @Test
    @DisplayName("Deve preservar descrição nos limites e validar atualização com controle otimista")
    void deveAtualizarComControleOtimista() {
        KieEngine persisted = new KieEngine(
            "id-1", KEY, EngineType.APACHE_KIE_DMN,
            "abc", "a".repeat(KieEngine.MAX_DESCRIPTION_LENGTH),
            "http://example.org/dmn", "M", 1, 0L, NOW, NOW
        );
        Instant later = NOW.plusSeconds(30);

        KieEngine updated = persisted.update(
            "a".repeat(KieEngine.MAX_NAME_LENGTH),
            " Descrição atualizada ",
            "https://example.org/dmn/v2",
            "n".repeat(KieEngine.MAX_MODEL_NAME_LENGTH),
            0L,
            later
        );

        assertThat(updated.name()).hasSize(KieEngine.MAX_NAME_LENGTH);
        assertThat(updated.description()).isEqualTo("Descrição atualizada");
        assertThat(updated.modelNamespace()).isEqualTo("https://example.org/dmn/v2");
        assertThat(updated.modelName()).hasSize(KieEngine.MAX_MODEL_NAME_LENGTH);
        assertThat(updated.latestPublishedVersion()).isEqualTo(1);
        assertThat(updated.updatedAt()).isEqualTo(later);

        assertThatThrownBy(() -> persisted.update("Novo Nome", null, NAMESPACE, "M", 1L, later))
            .isInstanceOf(KieEngineConcurrencyException.class);
        assertThatThrownBy(() -> persisted.update("Novo Nome", null, NAMESPACE, "M", null, later))
            .isInstanceOf(InvalidKieEngineMetadataException.class)
            .extracting("field")
            .isEqualTo("version");
        assertThatThrownBy(() -> persisted.update("Novo Nome", null, NAMESPACE, "M", -1L, later))
            .isInstanceOf(InvalidKieEngineMetadataException.class)
            .extracting("field")
            .isEqualTo("version");
    }

    @Test
    @DisplayName("Deve rejeitar invariantes estruturais inválidas no construtor do agregado")
    void deveRejeitarInvariantesInvalidas() {
        assertThatThrownBy(() -> KieEngine.createNew(null, KEY, "Nome", null, NAMESPACE, "M", NOW))
            .isInstanceOf(InvalidKieEngineMetadataException.class).extracting("field").isEqualTo("id");
        assertThatThrownBy(() -> KieEngine.createNew("   ", KEY, "Nome", null, NAMESPACE, "M", NOW))
            .isInstanceOf(InvalidKieEngineMetadataException.class).extracting("field").isEqualTo("id");
        assertThatThrownBy(() -> KieEngine.createNew("id", null, "Nome", null, NAMESPACE, "M", NOW))
            .isInstanceOf(InvalidKieEngineMetadataException.class).extracting("field").isEqualTo("engineKey");
        assertThatThrownBy(() -> new KieEngine("id", KEY, null, "Nome", null, NAMESPACE, "M", null, 0L, NOW, NOW))
            .isInstanceOf(InvalidKieEngineMetadataException.class).extracting("field").isEqualTo("engineType");
        assertThatThrownBy(() -> new KieEngine("id", KEY, EngineType.APACHE_KIE_DMN, "Nome", null, NAMESPACE, "M", 0, 0L, NOW, NOW))
            .isInstanceOf(InvalidKieEngineMetadataException.class).extracting("field").isEqualTo("latestPublishedVersion");
        assertThatThrownBy(() -> new KieEngine("id", KEY, EngineType.APACHE_KIE_DMN, "Nome", null, NAMESPACE, "M", null, -1L, NOW, NOW))
            .isInstanceOf(InvalidKieEngineMetadataException.class).extracting("field").isEqualTo("version");
        assertThatThrownBy(() -> KieEngine.createNew("id", KEY, "Nome", null, NAMESPACE, "M", null))
            .isInstanceOf(InvalidKieEngineMetadataException.class).extracting("field").isEqualTo("timestamps");
        assertThatThrownBy(() -> new KieEngine("id", KEY, EngineType.APACHE_KIE_DMN, "Nome", null, NAMESPACE, "M", null, 0L, NOW, null))
            .isInstanceOf(InvalidKieEngineMetadataException.class).extracting("field").isEqualTo("timestamps");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = { "ab" })
    @DisplayName("Deve rejeitar nomes ausentes ou fora do tamanho permitido")
    void deveRejeitarNomesInvalidos(String invalidName) {
        assertThatThrownBy(() -> KieEngine.createNew("id", KEY, invalidName, null, NAMESPACE, "M", NOW))
            .isInstanceOf(InvalidKieEngineMetadataException.class)
            .extracting("field")
            .isEqualTo("name");
    }

    @Test
    @DisplayName("Deve rejeitar nome, descrição, namespace e modelName acima dos limites")
    void deveRejeitarTamanhosAcimaDoLimite() {
        String longName = "a".repeat(KieEngine.MAX_NAME_LENGTH + 1);
        String longDesc = "d".repeat(KieEngine.MAX_DESCRIPTION_LENGTH + 1);
        String longNs = "https://example.org/" + "x".repeat(KieEngine.MAX_NAMESPACE_LENGTH);
        String longModel = "m".repeat(KieEngine.MAX_MODEL_NAME_LENGTH + 1);

        assertThatThrownBy(() -> KieEngine.createNew("id", KEY, longName, null, NAMESPACE, "M", NOW))
            .isInstanceOf(InvalidKieEngineMetadataException.class).extracting("field").isEqualTo("name");
        assertThatThrownBy(() -> KieEngine.createNew("id", KEY, "Nome", longDesc, NAMESPACE, "M", NOW))
            .isInstanceOf(InvalidKieEngineMetadataException.class).extracting("field").isEqualTo("description");
        assertThatThrownBy(() -> KieEngine.createNew("id", KEY, "Nome", null, longNs, "M", NOW))
            .isInstanceOf(InvalidKieEngineMetadataException.class).extracting("field").isEqualTo("modelNamespace");
        assertThatThrownBy(() -> KieEngine.createNew("id", KEY, "Nome", null, NAMESPACE, longModel, NOW))
            .isInstanceOf(InvalidKieEngineMetadataException.class).extracting("field").isEqualTo("modelName");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
        "sem-esquema",
        "ftp://servidor/dmn",
        "https://plataforma-decisao.local/com espaco",
        "https:///sem-host",
        "http://[invalido",
        "urn:"
    })
    @DisplayName("Deve rejeitar namespaces DMN nulos, sem esquema permitido ou com URI inválida")
    void deveRejeitarNamespacesInvalidos(String invalidNamespace) {
        assertThatThrownBy(() -> KieEngine.createNew("id", KEY, "Nome", null, invalidNamespace, "CreditoPF", NOW))
            .isInstanceOf(InvalidKieEngineMetadataException.class)
            .extracting("field")
            .isEqualTo("modelNamespace");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = { "   " })
    @DisplayName("Deve rejeitar modelName nulo ou em branco")
    void deveRejeitarModelNameInvalido(String invalidModelName) {
        assertThatThrownBy(() -> KieEngine.createNew("id", KEY, "Nome", null, NAMESPACE, invalidModelName, NOW))
            .isInstanceOf(InvalidKieEngineMetadataException.class)
            .extracting("field")
            .isEqualTo("modelName");
    }

    @Test
    @DisplayName("Deve validar comandos, query de listagem, paginação imutável e sort fields")
    void deveValidarPortasInEModelosAuxiliares() {
        ListKieEnginesQuery defaultQuery = new ListKieEnginesQuery(0, 20, null, null, "   ");
        assertThat(defaultQuery.sortField()).isEqualTo(KieEngineSortField.CREATED_AT);
        assertThat(defaultQuery.sortDirection()).isEqualTo(KieSortDirection.DESC);
        assertThat(defaultQuery.search()).isNull();

        ListKieEnginesQuery boundedQuery = new ListKieEnginesQuery(
            1, ListKieEnginesQuery.MAX_PAGE_SIZE, KieEngineSortField.ENGINE_KEY, KieSortDirection.ASC, " cred "
        );
        assertThat(boundedQuery.search()).isEqualTo("cred");
        assertThat(boundedQuery.sortField().propertyName()).isEqualTo("engineKey");
        assertThat(KieEngineSortField.NAME.propertyName()).isEqualTo("name");

        assertThatThrownBy(() -> new ListKieEnginesQuery(-1, 20, null, null, null))
            .isInstanceOf(InvalidKieEngineMetadataException.class).extracting("field").isEqualTo("page");
        assertThatThrownBy(() -> new ListKieEnginesQuery(0, 0, null, null, null))
            .isInstanceOf(InvalidKieEngineMetadataException.class).extracting("field").isEqualTo("size");
        assertThatThrownBy(() -> new ListKieEnginesQuery(0, ListKieEnginesQuery.MAX_PAGE_SIZE + 1, null, null, null))
            .isInstanceOf(InvalidKieEngineMetadataException.class).extracting("field").isEqualTo("size");
        assertThatThrownBy(() -> new ListKieEnginesQuery(0, 20, null, null, "s".repeat(ListKieEnginesQuery.MAX_SEARCH_LENGTH + 1)))
            .isInstanceOf(InvalidKieEngineMetadataException.class).extracting("field").isEqualTo("search");

        assertThatThrownBy(() -> new CreateKieEngineCommand(null, "Nome", null, NAMESPACE, "M"))
            .isInstanceOf(InvalidKieEngineMetadataException.class).extracting("field").isEqualTo("engineKey");
        assertThatThrownBy(() -> new UpdateKieEngineCommand(null, "Nome", null, NAMESPACE, "M", 0L))
            .isInstanceOf(InvalidKieEngineMetadataException.class).extracting("field").isEqualTo("engineKey");

        KieEnginePage emptyPage = new KieEnginePage(null, 0, 20, 0, 0);
        assertThat(emptyPage.items()).isEmpty();
        KieEngine item = KieEngine.createNew("id", KEY, "Nome", null, NAMESPACE, "M", NOW);
        KieEnginePage pageWithItem = new KieEnginePage(List.of(item), 0, 20, 1, 1);
        assertThat(pageWithItem.items()).containsExactly(item);
    }
}
