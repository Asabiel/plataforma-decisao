package com.plataformadecisao.kieruntime.evaluation.adapter.in.web;

import com.plataformadecisao.kieruntime.evaluation.adapter.in.web.dto.EvaluateKieDmnRequest;
import com.plataformadecisao.kieruntime.evaluation.adapter.in.web.dto.EvaluateKieDmnResponse;
import com.plataformadecisao.kieruntime.evaluation.adapter.in.web.dto.KieRuntimeInfoResponse;
import com.plataformadecisao.kieruntime.evaluation.domain.model.KieEvaluationCommand;
import com.plataformadecisao.kieruntime.evaluation.domain.port.in.EvaluateKieDmnUseCase;
import com.plataformadecisao.kieruntime.evaluation.domain.port.in.GetKieRuntimeInfoUseCase;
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
 * Endpoints REST síncronos da instância isolada de execução Apache KIE DMN ({@code ENGINE_KEY}).
 */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "KIE Engine Runtime Evaluation", description = "Avaliação síncrona DMN pré-compilada e status da instância isolada")
public class KieEvaluationController {

    private final EvaluateKieDmnUseCase evaluateUseCase;
    private final GetKieRuntimeInfoUseCase getInfoUseCase;
    private final KieEvaluationWebMapper mapper;

    public KieEvaluationController(
        EvaluateKieDmnUseCase evaluateUseCase,
        GetKieRuntimeInfoUseCase getInfoUseCase,
        KieEvaluationWebMapper mapper
    ) {
        this.evaluateUseCase = evaluateUseCase;
        this.getInfoUseCase = getInfoUseCase;
        this.mapper = mapper;
    }

    @PostMapping("/evaluate")
    @Operation(summary = "Avalia o payload JSON contra o modelo DMN pré-compilado ativo em memória")
    public ResponseEntity<EvaluateKieDmnResponse> evaluate(
        @Valid @RequestBody EvaluateKieDmnRequest request,
        HttpServletRequest httpRequest
    ) {
        String correlationId = httpRequest.getHeader(CorrelationIdFilter.HEADER_NAME);
        KieEvaluationCommand command = new KieEvaluationCommand(
            request.input(), request.decisionNames(), request.routingKey(), correlationId
        );
        return ResponseEntity.ok(mapper.toEvaluateResponse(evaluateUseCase.evaluate(command)));
    }

    @GetMapping("/runtime/info")
    @Operation(summary = "Consulta o estado operacional e o snapshot DMN pré-compilado carregado na instância")
    public ResponseEntity<KieRuntimeInfoResponse> runtimeInfo() {
        return ResponseEntity.ok(mapper.toRuntimeInfoResponse(getInfoUseCase.getInfo()));
    }
}
