package com.plataformadecisao.controlplane.topology.adapter.in.web;

import com.plataformadecisao.controlplane.topology.adapter.in.web.dto.EngineTopologyResponse;
import com.plataformadecisao.controlplane.topology.adapter.in.web.dto.TopologyResponse;
import com.plataformadecisao.controlplane.topology.domain.model.ConnectivityStatus;
import com.plataformadecisao.controlplane.topology.domain.model.TopologyEngineType;
import com.plataformadecisao.controlplane.topology.domain.model.TopologyFilter;
import com.plataformadecisao.controlplane.topology.domain.model.VersionSyncStatus;
import com.plataformadecisao.controlplane.topology.domain.port.in.GetTopologyUseCase;
import com.plataformadecisao.controlplane.topology.domain.port.in.ListEngineInstancesUseCase;
import com.plataformadecisao.core.engine.EngineKey;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoints REST de observabilidade e topologia das instâncias isoladas no Portal (US-006, US-014).
 */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Topology", description = "Topologia em tempo real e sincronização de versão das instâncias isoladas")
public class TopologyController {

    private final GetTopologyUseCase getTopologyUseCase;
    private final ListEngineInstancesUseCase listEngineInstancesUseCase;
    private final TopologyWebMapper mapper;

    public TopologyController(
        GetTopologyUseCase getTopologyUseCase,
        ListEngineInstancesUseCase listEngineInstancesUseCase,
        TopologyWebMapper mapper
    ) {
        this.getTopologyUseCase = getTopologyUseCase;
        this.listEngineInstancesUseCase = listEngineInstancesUseCase;
        this.mapper = mapper;
    }

    @GetMapping("/topology")
    @Operation(summary = "Consulta a topologia consolidada de motores e instâncias em execução")
    public ResponseEntity<TopologyResponse> getTopology(
        @RequestParam(name = "engineKey", required = false) String rawEngineKey,
        @RequestParam(name = "engineType", required = false) TopologyEngineType engineType,
        @RequestParam(name = "status", required = false) ConnectivityStatus status,
        @RequestParam(name = "syncStatus", required = false) VersionSyncStatus syncStatus
    ) {
        EngineKey parsedKey = (rawEngineKey == null || rawEngineKey.isBlank()) ? null : new EngineKey(rawEngineKey);
        TopologyFilter filter = new TopologyFilter(parsedKey, engineType, status, syncStatus);
        return ResponseEntity.ok(mapper.toResponse(getTopologyUseCase.getTopology(filter)));
    }

    @GetMapping("/engines/{engineKey}/instances")
    @Operation(summary = "Lista as instâncias em execução vinculadas a um motor nativo cadastrado")
    public ResponseEntity<EngineTopologyResponse> listEngineInstances(@PathVariable("engineKey") String rawEngineKey) {
        return ResponseEntity.ok(mapper.toEngineResponse(listEngineInstancesUseCase.listByEngine(new EngineKey(rawEngineKey))));
    }

    @GetMapping("/kie-engines/{engineKey}/instances")
    @Operation(summary = "Lista as instâncias em execução vinculadas a um motor Apache KIE DMN cadastrado")
    public ResponseEntity<EngineTopologyResponse> listKieEngineInstances(@PathVariable("engineKey") String rawEngineKey) {
        return ResponseEntity.ok(mapper.toEngineResponse(listEngineInstancesUseCase.listByKieEngine(new EngineKey(rawEngineKey))));
    }
}
