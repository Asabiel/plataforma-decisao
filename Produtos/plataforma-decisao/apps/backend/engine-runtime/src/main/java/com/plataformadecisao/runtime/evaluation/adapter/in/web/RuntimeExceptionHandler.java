package com.plataformadecisao.runtime.evaluation.adapter.in.web;

import com.plataformadecisao.core.evaluation.InvalidEvaluationInputException;
import com.plataformadecisao.runtime.enrichment.domain.exception.EnrichmentUnavailableException;
import com.plataformadecisao.runtime.ml.domain.exception.MlModelNotReadyException;
import com.plataformadecisao.runtime.evaluation.adapter.in.web.dto.FieldViolationResponse;
import com.plataformadecisao.runtime.evaluation.domain.exception.EngineSnapshotNotLoadedException;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Traduz exceções do runtime isolado em respostas {@link ProblemDetail} (RFC 9457).
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RuntimeExceptionHandler {

    static final String ERROR_TYPE_BASE = "https://api.plataforma-decisao.local/errors/";
    private static final Logger log = LoggerFactory.getLogger(RuntimeExceptionHandler.class);

    private final Clock clock;

    public RuntimeExceptionHandler(ObjectProvider<Clock> clockProvider) {
        this.clock = clockProvider.getIfAvailable(Clock::systemUTC);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ProblemDetail> onBeanValidation(MethodArgumentNotValidException ex, HttpServletRequest request) {
        List<FieldViolationResponse> violations = new ArrayList<>();
        for (FieldError fieldError : ex.getBindingResult().getFieldErrors()) {
            violations.add(new FieldViolationResponse(fieldError.getField(), fieldError.getDefaultMessage()));
        }
        for (ObjectError globalError : ex.getBindingResult().getGlobalErrors()) {
            violations.add(new FieldViolationResponse(globalError.getObjectName(), globalError.getDefaultMessage()));
        }
        return build(HttpStatus.BAD_REQUEST, "validation-error", "Requisição inválida",
            "Um ou mais campos da requisição são inválidos.", "VALIDATION_ERROR", violations, request);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ProblemDetail> onUnreadableBody(HttpMessageNotReadableException ex, HttpServletRequest request) {
        return build(HttpStatus.BAD_REQUEST, "validation-error", "Requisição inválida",
            "Corpo JSON ausente, malformado ou com tipos inválidos.", "VALIDATION_ERROR", List.of(), request);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<ProblemDetail> onIllegalArgument(IllegalArgumentException ex, HttpServletRequest request) {
        return build(HttpStatus.BAD_REQUEST, "validation-error", "Requisição inválida",
            ex.getMessage(), "VALIDATION_ERROR", List.of(), request);
    }

    @ExceptionHandler(InvalidEvaluationInputException.class)
    ResponseEntity<ProblemDetail> onInvalidEvaluationInput(
        InvalidEvaluationInputException ex,
        HttpServletRequest request
    ) {
        List<FieldViolationResponse> violations = ex.getViolations().stream()
            .map(v -> new FieldViolationResponse(v.field(), v.message()))
            .toList();
        return build(HttpStatus.UNPROCESSABLE_CONTENT, "business-rule-violation", "Payload de entrada inválido",
            ex.getMessage(), ex.getCode(), violations, request);
    }

    @ExceptionHandler(EngineSnapshotNotLoadedException.class)
    ResponseEntity<ProblemDetail> onNotReady(EngineSnapshotNotLoadedException ex, HttpServletRequest request) {
        return build(HttpStatus.SERVICE_UNAVAILABLE, "engine-not-ready", "Motor ainda sem versão publicada",
            ex.getMessage(), ex.getCode(), List.of(), request);
    }

    @ExceptionHandler(EnrichmentUnavailableException.class)
    ResponseEntity<ProblemDetail> onEnrichmentUnavailable(EnrichmentUnavailableException ex, HttpServletRequest request) {
        return build(HttpStatus.SERVICE_UNAVAILABLE, "enrichment-unavailable", "Conector de enriquecimento indisponível",
            ex.getMessage(), ex.getCode(), List.of(), request);
    }

    @ExceptionHandler(MlModelNotReadyException.class)
    ResponseEntity<ProblemDetail> onMlModelNotReady(MlModelNotReadyException ex, HttpServletRequest request) {
        return build(HttpStatus.SERVICE_UNAVAILABLE, "ml-model-not-ready", "Modelo ML obrigatório não carregado",
            ex.getMessage(), ex.getCode(), List.of(), request);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ProblemDetail> onUnexpected(Exception ex, HttpServletRequest request) {
        log.error("Erro inesperado no engine-runtime para {} {}", request.getMethod(), request.getRequestURI(), ex);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, "internal-server-error", "Erro interno do servidor",
            "Ocorreu um erro interno inesperado na avaliação.", "INTERNAL_ERROR", List.of(), request);
    }

    private ResponseEntity<ProblemDetail> build(
        HttpStatus status,
        String slug,
        String title,
        String detail,
        String code,
        List<FieldViolationResponse> violations,
        HttpServletRequest request
    ) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(URI.create(ERROR_TYPE_BASE + slug));
        problem.setTitle(title);
        problem.setInstance(URI.create(request.getRequestURI()));
        problem.setProperty("code", code);
        problem.setProperty("correlationId", resolveCorrelationId(request));
        problem.setProperty("timestamp", clock.instant());
        problem.setProperty("errors", violations == null ? List.of() : violations);
        return ResponseEntity.status(status)
            .contentType(MediaType.APPLICATION_PROBLEM_JSON)
            .body(problem);
    }

    private static String resolveCorrelationId(HttpServletRequest request) {
        String fromMdc = MDC.get(CorrelationIdFilter.MDC_KEY);
        return fromMdc != null ? fromMdc : request.getHeader(CorrelationIdFilter.HEADER_NAME);
    }
}
