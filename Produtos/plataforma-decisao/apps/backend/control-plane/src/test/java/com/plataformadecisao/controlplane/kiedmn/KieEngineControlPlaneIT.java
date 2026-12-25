package com.plataformadecisao.controlplane.kiedmn;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.plataformadecisao.controlplane.engine.adapter.out.persistence.SpringDataEngineRepository;
import com.plataformadecisao.controlplane.kiedmn.adapter.out.persistence.KieEngineDocument;
import com.plataformadecisao.controlplane.kiedmn.adapter.out.persistence.SpringDataKieEngineRepository;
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
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.mongodb.MongoDBContainer;

/**
 * Integração ponta a ponta do domínio segregado Apache KIE DMN com MongoDB 8 real (Testcontainers) — US-009.
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
        "app.topology.consumer.auto-startup=false",
        "app.audit.consumer.auto-startup=false", "app.analytics.consumer.auto-startup=false",
        "app.experiment.shadow-consumer.auto-startup=false",
        "management.endpoint.health.show-details=always"
    }
)
@AutoConfigureMockMvc
@Testcontainers
class KieEngineControlPlaneIT {

    @Container
    @ServiceConnection
    static MongoDBContainer mongoDBContainer = new MongoDBContainer("mongo:8");

    private static final String BASE = "/api/v1/kie-engines";
    private static final String NATIVE_BASE = "/api/v1/engines";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private SpringDataKieEngineRepository kieRepository;

    @Autowired
    private SpringDataEngineRepository nativeRepository;

    @Autowired
    private MongoTemplate mongoTemplate;

    @BeforeEach
    void cleanCollections() {
        kieRepository.deleteAll();
        nativeRepository.deleteAll();
    }

    @Test
    @DisplayName("Deve criar os índices obrigatórios da coleção kie_engines")
    void deveCriarIndicesObrigatorios() {
        List<IndexInfo> indexes = mongoTemplate.indexOps(KieEngineDocument.class).getIndexInfo();
        Map<String, IndexInfo> byName = indexes.stream()
            .collect(Collectors.toMap(IndexInfo::getName, index -> index));

        assertThat(byName).containsKeys(
            "idx_kie_engines_tenant_engine_key_unique",
            "idx_kie_engines_created_at_desc",
            "idx_kie_engines_name"
        );
        assertThat(byName.get("idx_kie_engines_tenant_engine_key_unique").isUnique()).isTrue();
    }

    @Test
    @DisplayName("CT-01: Actuator /actuator/health deve reportar componente kieDmn UP com versão 10.2.0")
    void deveExporHealthIndicatorKieDmnUp() throws Exception {
        mockMvc.perform(get("/actuator/health"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("UP"))
            .andExpect(jsonPath("$.components.kieDmn.status").value("UP"))
            .andExpect(jsonPath("$.components.kieDmn.details.engineType").value("APACHE_KIE_DMN"))
            .andExpect(jsonPath("$.components.kieDmn.details.kieVersion").value("10.2.0"));
    }

    @Test
    @DisplayName("CT-02..CT-06: ciclo completo CRUD, concorrência 409 e segregação total com motores nativos")
    void deveExecutarCicloCompletoESegregacao() throws Exception {
        String createDmn = """
            {
              "engineKey": "credito-dmn",
              "name": "Avaliação de Crédito DMN",
              "description": "Decisão composta com DRD.",
              "modelNamespace": "https://plataforma-decisao.local/dmn/credito-dmn",
              "modelName": "CreditoPF"
            }
            """;

        String createDmnSecond = """
            {
              "engineKey": "fraude-dmn",
              "name": "Antifraude DMN",
              "description": "Regras FEEL para score.",
              "modelNamespace": "https://plataforma-decisao.local/dmn/fraude-dmn",
              "modelName": "FraudeScore"
            }
            """;

        String createNative = """
            {
              "engineKey": "motor-nativo-exemplo",
              "name": "Motor Nativo Preso em Engines",
              "description": "Não deve vazar para kie-engines.",
              "inputFields": [ { "name": "idade", "type": "NUMBER", "required": true } ],
              "outputFields": [ { "name": "aprovado", "type": "BOOLEAN" } ]
            }
            """;

        // Cria dois motores DMN e um nativo
        mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(createDmn))
            .andExpect(status().isCreated())
            .andExpect(header().string("Location", BASE + "/credito-dmn"))
            .andExpect(jsonPath("$.engineType").value("APACHE_KIE_DMN"))
            .andExpect(jsonPath("$.version").value(0));

        mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(createDmnSecond))
            .andExpect(status().isCreated());

        mockMvc.perform(post(NATIVE_BASE).contentType(MediaType.APPLICATION_JSON).content(createNative))
            .andExpect(status().isCreated());

        // Segregação estrita: DMN lista apenas 2 DMN; nativo lista apenas 1 nativo
        mockMvc.perform(get(BASE).param("sort", "engineKey,asc"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.items", hasSize(2)))
            .andExpect(jsonPath("$.items[0].engineKey").value("credito-dmn"))
            .andExpect(jsonPath("$.items[1].engineKey").value("fraude-dmn"))
            .andExpect(jsonPath("$.totalElements").value(2));

        mockMvc.perform(get(NATIVE_BASE))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.items", hasSize(1)))
            .andExpect(jsonPath("$.items[0].engineKey").value("motor-nativo-exemplo"));

        // Busca filtrada por termo no modelo/descrição DMN
        mockMvc.perform(get(BASE).param("search", "FraudeScore"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.items", hasSize(1)))
            .andExpect(jsonPath("$.items[0].engineKey").value("fraude-dmn"));

        // Duplicidade 409 e engineKey inválido 422
        mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(createDmn))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("KIE_ENGINE_ALREADY_EXISTS"));

        mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content("""
            {
              "engineKey": "Credito_Invalido",
              "name": "Inválido",
              "modelNamespace": "https://plataforma-decisao.local/dmn/inv",
              "modelName": "Invalido"
            }
            """))
            .andExpect(status().isUnprocessableContent())
            .andExpect(jsonPath("$.code").value("RN-001"));

        mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content("""
            {
              "engineKey": "credito-dmn-invalido-ns",
              "name": "Namespace Inválido",
              "modelNamespace": "ftp://servidor-nao-suportado/modelo",
              "modelName": "Invalido"
            }
            """))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("INVALID_KIE_ENGINE_METADATA"));

        // Detalhe + atualização com version 0 -> 1
        mockMvc.perform(get(BASE + "/credito-dmn"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.modelNamespace").value("https://plataforma-decisao.local/dmn/credito-dmn"))
            .andExpect(jsonPath("$.version").value(0));

        String updateBody = """
            {
              "name": "Crédito DMN Atualizado",
              "description": "Versão revisada.",
              "modelNamespace": "https://plataforma-decisao.local/dmn/credito-dmn-v2",
              "modelName": "CreditoPFV2",
              "version": 0
            }
            """;

        mockMvc.perform(put(BASE + "/credito-dmn").contentType(MediaType.APPLICATION_JSON).content(updateBody))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("Crédito DMN Atualizado"))
            .andExpect(jsonPath("$.modelName").value("CreditoPFV2"))
            .andExpect(jsonPath("$.version").value(1));

        // Reenvio com versão obsoleta 0 -> 409 optimistic lock
        mockMvc.perform(put(BASE + "/credito-dmn").contentType(MediaType.APPLICATION_JSON).content(updateBody))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("KIE_ENGINE_CONCURRENCY_CONFLICT"));
    }
}
