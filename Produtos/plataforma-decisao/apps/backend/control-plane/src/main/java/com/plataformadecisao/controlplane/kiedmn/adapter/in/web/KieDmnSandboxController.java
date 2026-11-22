package com.plataformadecisao.controlplane.kiedmn.adapter.in.web;

import com.plataformadecisao.controlplane.kiedmn.adapter.in.web.dto.SimulateKieDmnRequest;
import com.plataformadecisao.controlplane.kiedmn.adapter.in.web.dto.SimulateKieDmnResponse;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnSimulationOutcome;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.SimulateKieDmnUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoint REST stateless/read-only para simulação no Sandbox DMN da área Apache KIE (US-011).
 */
@RestController
@RequestMapping("/api/v1/kie-engines/{engineKey}/simulate")
@Tag(name = "KIE DMN Sandbox", description = "Simulação read-only de modelos DMN/FEEL no Sandbox do Portal")
public class KieDmnSandboxController {

    private final SimulateKieDmnUseCase simulateUseCase;
    private final KieDmnSandboxWebMapper mapper;

    public KieDmnSandboxController(
        SimulateKieDmnUseCase simulateUseCase,
        KieDmnSandboxWebMapper mapper
    ) {
        this.simulateUseCase = simulateUseCase;
        this.mapper = mapper;
    }

    @PostMapping
    @Operation(summary = "Simula a avaliação do rascunho ou snapshot publicado de um motor Apache KIE DMN")
    public ResponseEntity<SimulateKieDmnResponse> simulate(
        @PathVariable String engineKey,
        @Valid @RequestBody SimulateKieDmnRequest request
    ) {
        KieDmnSimulationOutcome outcome = simulateUseCase.simulate(mapper.toCommand(engineKey, request));
        return ResponseEntity.ok(mapper.toResponse(outcome));
    }
}
