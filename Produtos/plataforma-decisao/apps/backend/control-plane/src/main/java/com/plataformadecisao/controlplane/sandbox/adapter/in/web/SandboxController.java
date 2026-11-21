package com.plataformadecisao.controlplane.sandbox.adapter.in.web;

import com.plataformadecisao.controlplane.sandbox.adapter.in.web.dto.SimulationRequest;
import com.plataformadecisao.controlplane.sandbox.adapter.in.web.dto.SimulationResponse;
import com.plataformadecisao.controlplane.sandbox.domain.model.SimulationOutcome;
import com.plataformadecisao.controlplane.sandbox.domain.port.in.SimulateRuleUseCase;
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
 * Endpoint REST stateless/read-only para simulação de regras no Sandbox do Control Plane.
 */
@RestController
@RequestMapping("/api/v1/engines/{engineKey}/simulate")
@Tag(name = "Sandbox", description = "Simulação read-only de execução de regras no Sandbox do Portal")
public class SandboxController {

    private final SimulateRuleUseCase simulateRuleUseCase;
    private final SandboxWebMapper webMapper;

    public SandboxController(SimulateRuleUseCase simulateRuleUseCase, SandboxWebMapper webMapper) {
        this.simulateRuleUseCase = simulateRuleUseCase;
        this.webMapper = webMapper;
    }

    @PostMapping
    @Operation(summary = "Simula a avaliação do rascunho ou versão publicada de regras sem efeitos colaterais")
    public ResponseEntity<SimulationResponse> simulate(
        @PathVariable String engineKey,
        @Valid @RequestBody SimulationRequest request
    ) {
        SimulationOutcome outcome = simulateRuleUseCase.simulate(webMapper.toCommand(engineKey, request));
        return ResponseEntity.ok(webMapper.toResponse(outcome));
    }
}
