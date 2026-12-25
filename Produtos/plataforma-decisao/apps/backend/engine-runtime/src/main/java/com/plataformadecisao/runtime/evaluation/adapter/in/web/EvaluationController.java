package com.plataformadecisao.runtime.evaluation.adapter.in.web;

import com.plataformadecisao.runtime.evaluation.adapter.in.web.dto.EvaluateRequest;
import com.plataformadecisao.runtime.evaluation.adapter.in.web.dto.EvaluateResponse;
import com.plataformadecisao.runtime.evaluation.adapter.in.web.dto.RuntimeInfoResponse;
import com.plataformadecisao.runtime.evaluation.domain.model.RuntimeEvaluationOutcome;
import com.plataformadecisao.runtime.evaluation.domain.port.in.EvaluateDecisionUseCase;
import com.plataformadecisao.runtime.evaluation.domain.port.in.GetRuntimeStateUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoints REST síncronos da instância isolada de execução ({@code ENGINE_KEY}).
 */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Engine Runtime Evaluation", description = "Avaliação síncrona em memória e status da instância isolada")
public class EvaluationController {

    static final long MAX_PAYLOAD_BYTES = 65_536L;

    private final EvaluateDecisionUseCase evaluateUseCase;
    private final GetRuntimeStateUseCase getStateUseCase;
    private final EvaluationWebMapper mapper;

    public EvaluationController(
        EvaluateDecisionUseCase evaluateUseCase,
        GetRuntimeStateUseCase getStateUseCase,
        EvaluationWebMapper mapper
    ) {
        this.evaluateUseCase = evaluateUseCase;
        this.getStateUseCase = getStateUseCase;
        this.mapper = mapper;
    }

    @PostMapping("/evaluate")
    @Operation(summary = "Avalia o payload JSON contra o snapshot publicado ativo em memória")
    public ResponseEntity<EvaluateResponse> evaluate(
        @Valid @RequestBody EvaluateRequest request,
        HttpServletRequest httpRequest
    ) {
        if (httpRequest.getContentLengthLong() > MAX_PAYLOAD_BYTES) {
            throw new IllegalArgumentException(
                "Payload excede o limite máximo permitido de %d bytes (64 KB).".formatted(MAX_PAYLOAD_BYTES)
            );
        }
        String correlationId = httpRequest.getHeader(CorrelationIdFilter.HEADER_NAME);
        RuntimeEvaluationOutcome outcome = evaluateUseCase.evaluate(request.input(), request.routingKey(), correlationId);
        if (outcome == null) {
            outcome = evaluateUseCase.evaluate(request.input());
        }
        return ResponseEntity.ok(mapper.toEvaluateResponse(outcome));
    }

    @GetMapping("/runtime/info")
    @Operation(summary = "Consulta o estado operacional e a versão ativa carregada na instância")
    public ResponseEntity<RuntimeInfoResponse> runtimeInfo() {
        return ResponseEntity.ok(mapper.toRuntimeInfoResponse(getStateUseCase.getState()));
    }
}
