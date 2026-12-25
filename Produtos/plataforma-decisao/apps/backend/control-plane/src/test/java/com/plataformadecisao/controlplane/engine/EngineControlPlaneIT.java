package com.plataformadecisao.controlplane.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.plataformadecisao.controlplane.engine.adapter.out.persistence.EngineDocument;
import com.plataformadecisao.controlplane.engine.adapter.out.persistence.SpringDataEngineRepository;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.IndexInfo;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mongodb.MongoDBContainer;

/**
 * Integração ponta a ponta do Control Plane com MongoDB 8 real (Testcontainers) — US-001.
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
        "app.topology.consumer.auto-startup=false",
        "app.audit.consumer.auto-startup=false", "app.analytics.consumer.auto-startup=false",
        "app.experiment.shadow-consumer.auto-startup=false"
    }
)
@AutoConfigureMockMvc
@Testcontainers
class EngineControlPlaneIT {

    @Container
    @ServiceConnection
    static MongoDBContainer mongoDBContainer = new MongoDBContainer("mongo:8");

    private static final String BASE = "/api/v1/engines";

    private static final String CREATE_BODY = """
        {
          "engineKey": "%s",
          "name": "Elegibilidade de Crédito",
          "description": "Avalia elegibilidade de crédito PF.",
          "inputFields": [
            { "name": "idade", "type": "NUMBER", "required": true },
            { "name": "possuiConta", "type": "BOOLEAN", "required": false }
          ],
          "outputFields": [ { "name": "aprovado", "type": "BOOLEAN" } ]
        }
        """;

    private static final String UPDATE_BODY = """
        {
          "name": "%s",
          "inputFields": [ { "name": "idade", "type": "NUMBER", "required": true } ],
          "outputFields": [ { "name": "aprovado", "type": "BOOLEAN" }, { "name": "motivo", "type": "STRING" } ],
          "version": %d
        }
        """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private SpringDataEngineRepository repository;

    @Autowired
    private MongoTemplate mongoTemplate;

    @BeforeEach
    void cleanCollection() {
        repository.deleteAll();
    }

    private ResultActions create(String engineKey) throws Exception {
        return mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON)
            .content(CREATE_BODY.formatted(engineKey)));
    }

    private ResultActions update(String engineKey, String name, long version) throws Exception {
        return mockMvc.perform(put(BASE + "/" + engineKey).contentType(MediaType.APPLICATION_JSON)
            .content(UPDATE_BODY.formatted(name, version)));
    }

    @Test
    @DisplayName("Deve criar os índices obrigatórios da coleção engines")
    void shouldCreateRequiredIndexes() {
        List<IndexInfo> indexes = mongoTemplate.indexOps(EngineDocument.class).getIndexInfo();
        Map<String, IndexInfo> byName = indexes.stream()
            .collect(Collectors.toMap(IndexInfo::getName, index -> index));

        assertThat(byName).containsKeys(
            "idx_engines_tenant_engine_key_unique", "idx_engines_created_at_desc", "idx_engines_name");
        assertThat(byName.get("idx_engines_tenant_engine_key_unique").isUnique()).isTrue();
    }

    @Test
    @DisplayName("CT-01 -> CT-02 -> CT-03: cadastrar, listar, consultar e atualizar motor")
    void shouldRunMainJourney() throws Exception {
        create("elegibilidade-credito")
            .andExpect(status().isCreated())
            .andExpect(header().string("Location", BASE + "/elegibilidade-credito"))
            .andExpect(jsonPath("$.version").value(0))
            .andExpect(jsonPath("$.latestPublishedVersion").doesNotExist())
            .andExpect(jsonPath("$.createdAt").isString());
        create("alerta-fraude").andExpect(status().isCreated());

        mockMvc.perform(get(BASE).param("sort", "engineKey,asc"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.items", hasSize(2)))
            .andExpect(jsonPath("$.items[0].engineKey").value("alerta-fraude"))
            .andExpect(jsonPath("$.items[1].inputFieldCount").value(2))
            .andExpect(jsonPath("$.totalElements").value(2));
        mockMvc.perform(get(BASE).param("search", "CREDITO"))
            .andExpect(jsonPath("$.items", hasSize(1)))
            .andExpect(jsonPath("$.items[0].engineKey").value("elegibilidade-credito"));

        EngineDocument beforeUpdate = repository.findByEngineKey("elegibilidade-credito").orElseThrow();

        update("elegibilidade-credito", "Elegibilidade PF", 0)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.engineKey").value("elegibilidade-credito"))
            .andExpect(jsonPath("$.name").value("Elegibilidade PF"))
            .andExpect(jsonPath("$.version").value(1))
            .andExpect(jsonPath("$.outputFields", hasSize(2)));

        EngineDocument afterUpdate = repository.findByEngineKey("elegibilidade-credito").orElseThrow();
        assertThat(afterUpdate.getVersion()).isEqualTo(1L);
        assertThat(afterUpdate.getCreatedAt()).isEqualTo(beforeUpdate.getCreatedAt());
        assertThat(afterUpdate.getId()).isEqualTo(beforeUpdate.getId());

        mockMvc.perform(get(BASE + "/elegibilidade-credito"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("Elegibilidade PF"));
    }

    @Test
    @DisplayName("CT-06: cadastro duplicado retorna 409 RN-001 e preserva o original")
    void shouldRejectDuplicate() throws Exception {
        create("elegibilidade-credito").andExpect(status().isCreated());

        create("elegibilidade-credito")
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("RN-001"));

        assertThat(repository.count()).isEqualTo(1);
        assertThat(repository.findByEngineKey("elegibilidade-credito").orElseThrow().getVersion()).isZero();
    }

    @Test
    @DisplayName("CT-10: atualização com versão obsoleta retorna 409 e preserva a alteração anterior")
    void shouldRejectStaleUpdate() throws Exception {
        create("elegibilidade-credito").andExpect(status().isCreated());
        update("elegibilidade-credito", "Alterado por A", 0).andExpect(status().isOk());

        update("elegibilidade-credito", "Alterado por B", 0)
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("OPTIMISTIC_LOCK_CONFLICT"));

        EngineDocument stored = repository.findByEngineKey("elegibilidade-credito").orElseThrow();
        assertThat(stored.getName()).isEqualTo("Alterado por A");
        assertThat(stored.getVersion()).isEqualTo(1L);
    }

    @Test
    @DisplayName("Erros reais serializados como ProblemDetail (400, 404, 422)")
    void shouldSerializeProblemDetails() throws Exception {
        mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON)
                .content(CREATE_BODY.formatted("motor-a").replace("\"BOOLEAN\", \"required\"", "\"DATE\", \"required\"")))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        create("Motor_Invalido")
            .andExpect(status().is(422))
            .andExpect(jsonPath("$.code").value("RN-001"));
        mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON)
                .content(CREATE_BODY.formatted("motor-b").replace("\"possuiConta\"", "\"IDADE\"")))
            .andExpect(status().is(422))
            .andExpect(jsonPath("$.code").value("DUPLICATE_CONTRACT_FIELD"));
        mockMvc.perform(get(BASE + "/motor-inexistente"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("ENGINE_NOT_FOUND"));

        assertThat(repository.count()).isZero();
    }
}
