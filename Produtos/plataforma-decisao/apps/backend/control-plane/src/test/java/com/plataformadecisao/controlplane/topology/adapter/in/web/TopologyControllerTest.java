package com.plataformadecisao.controlplane.topology.adapter.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.plataformadecisao.controlplane.engine.domain.exception.EngineNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieEngineNotFoundException;
import com.plataformadecisao.controlplane.topology.domain.model.ConnectivityStatus;
import com.plataformadecisao.controlplane.topology.domain.model.EngineTopologySummary;
import com.plataformadecisao.controlplane.topology.domain.model.InstanceTopologyView;
import com.plataformadecisao.controlplane.topology.domain.model.TopologyEngineType;
import com.plataformadecisao.controlplane.topology.domain.model.TopologyFilter;
import com.plataformadecisao.controlplane.topology.domain.model.TopologySnapshot;
import com.plataformadecisao.controlplane.topology.domain.model.VersionSyncStatus;
import com.plataformadecisao.controlplane.topology.domain.port.in.GetTopologyUseCase;
import com.plataformadecisao.controlplane.topology.domain.port.in.ListEngineInstancesUseCase;
import com.plataformadecisao.core.engine.EngineKey;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(TopologyController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(TopologyWebMapper.class)
class TopologyControllerTest {

    private static final String PROBLEM_JSON = "application/problem+json";
    private static final Instant NOW = Instant.parse("2026-11-21T15:10:00Z");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private GetTopologyUseCase getTopologyUseCase;

    @MockitoBean
    private ListEngineInstancesUseCase listEngineInstancesUseCase;

    @Test
    void shouldReturnTopologyAndAcceptEngineTypeFilters() throws Exception {
        EngineTopologySummary summary = new EngineTopologySummary(
            TopologyEngineType.APACHE_KIE_DMN,
            "credito-scorecard-dmn",
            "Crédito Scorecard DMN",
            true,
            3,
            1,
            0,
            1,
            List.of(new InstanceTopologyView(
                "kie-credito-1",
                TopologyEngineType.APACHE_KIE_DMN,
                "credito-scorecard-dmn",
                2,
                ConnectivityStatus.ONLINE,
                VersionSyncStatus.OUT_OF_SYNC,
                true,
                NOW.minusSeconds(300),
                NOW.minusSeconds(5),
                "172.18.0.11"
            ))
        );
        when(getTopologyUseCase.getTopology(any())).thenReturn(
            new TopologySnapshot(NOW, 30, 1, 1, 0, 1, List.of(summary))
        );

        mockMvc.perform(get("/api/v1/topology")
                .param("engineKey", "credito-scorecard-dmn")
                .param("engineType", "APACHE_KIE_DMN")
                .param("status", "ONLINE")
                .param("syncStatus", "OUT_OF_SYNC"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.engines[0].engineType").value("APACHE_KIE_DMN"))
            .andExpect(jsonPath("$.engines[0].instances[0].engineType").value("APACHE_KIE_DMN"))
            .andExpect(jsonPath("$.engines[0].instances[0].outdated").value(true));

        verify(getTopologyUseCase).getTopology(new TopologyFilter(
            new EngineKey("credito-scorecard-dmn"),
            TopologyEngineType.APACHE_KIE_DMN,
            ConnectivityStatus.ONLINE,
            VersionSyncStatus.OUT_OF_SYNC
        ));
    }

    @Test
    void shouldReturnNativeAndKieEngineInstancesOrHandleErrors() throws Exception {
        EngineKey creditoKey = new EngineKey("elegibilidade-credito");
        EngineKey kieKey = new EngineKey("credito-scorecard-dmn");
        when(listEngineInstancesUseCase.listByEngine(creditoKey)).thenReturn(
            new EngineTopologySummary(TopologyEngineType.NATIVE, "elegibilidade-credito", "Crédito", true, 3, 1, 0, 0, List.of())
        );
        when(listEngineInstancesUseCase.listByKieEngine(kieKey)).thenReturn(
            new EngineTopologySummary(TopologyEngineType.APACHE_KIE_DMN, "credito-scorecard-dmn", "Scorecard", true, 2, 1, 0, 0, List.of())
        );
        when(listEngineInstancesUseCase.listByEngine(new EngineKey("motor-inexistente")))
            .thenThrow(new EngineNotFoundException("motor-inexistente"));
        when(listEngineInstancesUseCase.listByKieEngine(new EngineKey("kie-inexistente")))
            .thenThrow(new KieEngineNotFoundException("kie-inexistente"));

        mockMvc.perform(get("/api/v1/engines/elegibilidade-credito/instances"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.engineType").value("NATIVE"))
            .andExpect(jsonPath("$.engineKey").value("elegibilidade-credito"));

        mockMvc.perform(get("/api/v1/kie-engines/credito-scorecard-dmn/instances"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.engineType").value("APACHE_KIE_DMN"))
            .andExpect(jsonPath("$.engineKey").value("credito-scorecard-dmn"));

        mockMvc.perform(get("/api/v1/topology").param("engineType", "DESCONHECIDO"))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
            .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        mockMvc.perform(get("/api/v1/kie-engines/kie-inexistente/instances"))
            .andExpect(status().isNotFound())
            .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
            .andExpect(jsonPath("$.code").value("KIE_ENGINE_NOT_FOUND"));

        mockMvc.perform(get("/api/v1/engines/motor-inexistente/instances"))
            .andExpect(status().isNotFound())
            .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
            .andExpect(jsonPath("$.code").value("ENGINE_NOT_FOUND"));

        mockMvc.perform(get("/api/v1/engines/Chave_Invalida/instances"))
            .andExpect(status().isUnprocessableContent())
            .andExpect(content().contentTypeCompatibleWith(PROBLEM_JSON))
            .andExpect(jsonPath("$.code").value("RN-001"));

        verifyNoInteractions(getTopologyUseCase);
    }
}
