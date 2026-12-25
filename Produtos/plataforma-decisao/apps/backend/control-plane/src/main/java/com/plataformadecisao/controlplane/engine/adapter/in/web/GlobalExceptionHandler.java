package com.plataformadecisao.controlplane.engine.adapter.in.web;

import com.plataformadecisao.controlplane.analysis.domain.exception.StaticAnalysisBlockedException;
import com.plataformadecisao.controlplane.ai.domain.exception.AiExceptions.AiProviderDisabledException;
import com.plataformadecisao.controlplane.ai.domain.exception.AiExceptions.AiProviderUnavailableException;
import com.plataformadecisao.controlplane.ai.domain.exception.AiExceptions.AiRateLimitExceededException;
import com.plataformadecisao.controlplane.ai.domain.exception.AiExceptions.InvalidCounterfactualRequestException;
import com.plataformadecisao.controlplane.gitops.domain.exception.GitOpsExceptions.GitOpsConfigNotFoundException;
import com.plataformadecisao.controlplane.gitops.domain.exception.GitOpsExceptions.InvalidGitOpsConfigException;
import com.plataformadecisao.controlplane.gitops.domain.exception.GitOpsExceptions.InvalidWebhookSignatureException;
import com.plataformadecisao.controlplane.mlregistry.domain.exception.MlRegistryExceptions.InvalidMlArtifactException;
import com.plataformadecisao.controlplane.mlregistry.domain.exception.MlRegistryExceptions.InvalidMlBindingException;
import com.plataformadecisao.controlplane.mlregistry.domain.exception.MlRegistryExceptions.MlArtifactTooLargeException;
import com.plataformadecisao.controlplane.mlregistry.domain.exception.MlRegistryExceptions.MlModelAlreadyExistsException;
import com.plataformadecisao.controlplane.mlregistry.domain.exception.MlRegistryExceptions.MlModelInUseException;
import com.plataformadecisao.controlplane.mlregistry.domain.exception.MlRegistryExceptions.MlModelNotFoundException;
import com.plataformadecisao.controlplane.promotion.domain.exception.PromotionExceptions.BundleChecksumMismatchException;
import com.plataformadecisao.controlplane.promotion.domain.exception.PromotionExceptions.InvalidBundleSignatureException;
import com.plataformadecisao.controlplane.promotion.domain.exception.PromotionExceptions.MissingBundleDependencyException;
import com.plataformadecisao.controlplane.promotion.domain.exception.PromotionExceptions.PromotionBundleNotFoundException;
import com.plataformadecisao.controlplane.tenant.domain.exception.TenantExceptions.InvalidTenantException;
import com.plataformadecisao.controlplane.tenant.domain.exception.TenantExceptions.TenantAccessDeniedException;
import com.plataformadecisao.controlplane.tenant.domain.exception.TenantExceptions.TenantAlreadyExistsException;
import com.plataformadecisao.controlplane.tenant.domain.exception.TenantExceptions.TenantNotFoundException;
import com.plataformadecisao.controlplane.analytics.domain.exception.AnalyticsExceptions.DriftAlertInvalidStateException;
import com.plataformadecisao.controlplane.analytics.domain.exception.AnalyticsExceptions.DriftAlertNotFoundException;
import com.plataformadecisao.controlplane.analytics.domain.exception.AnalyticsExceptions.InvalidAnalyticsQueryException;
import com.plataformadecisao.controlplane.analytics.domain.exception.AnalyticsExceptions.InvalidDriftPolicyException;
import com.plataformadecisao.controlplane.connector.domain.exception.ConnectorExceptions.ConnectorAlreadyExistsException;
import com.plataformadecisao.controlplane.connector.domain.exception.ConnectorExceptions.ConnectorConcurrencyException;
import com.plataformadecisao.controlplane.connector.domain.exception.ConnectorExceptions.ConnectorInUseException;
import com.plataformadecisao.controlplane.connector.domain.exception.ConnectorExceptions.ConnectorNotFoundException;
import com.plataformadecisao.controlplane.connector.domain.exception.ConnectorExceptions.InvalidBindingException;
import com.plataformadecisao.controlplane.connector.domain.exception.ConnectorExceptions.InvalidConnectorException;
import com.plataformadecisao.controlplane.connector.domain.exception.ConnectorExceptions.SsrfPolicyViolationException;
import com.plataformadecisao.controlplane.audit.domain.exception.AuditExceptions.AuditRecordNotFoundException;
import com.plataformadecisao.controlplane.audit.domain.exception.AuditExceptions.InvalidAuditPolicyException;
import com.plataformadecisao.controlplane.audit.domain.exception.AuditExceptions.InvalidAuditQueryException;
import com.plataformadecisao.controlplane.backtest.domain.exception.BacktestExceptions.BacktestFileTooLargeException;
import com.plataformadecisao.controlplane.backtest.domain.exception.BacktestExceptions.BacktestInvalidStateException;
import com.plataformadecisao.controlplane.backtest.domain.exception.BacktestExceptions.BacktestNotFoundException;
import com.plataformadecisao.controlplane.backtest.domain.exception.BacktestExceptions.BacktestRowLimitExceededException;
import com.plataformadecisao.controlplane.backtest.domain.exception.BacktestExceptions.InvalidBacktestConfigException;
import com.plataformadecisao.controlplane.engine.adapter.in.web.dto.FieldViolationResponse;
import com.plataformadecisao.controlplane.experiment.domain.exception.ExperimentExceptions.ActiveExperimentConflictException;
import com.plataformadecisao.controlplane.experiment.domain.exception.ExperimentExceptions.ExperimentAlreadyActiveException;
import com.plataformadecisao.controlplane.experiment.domain.exception.ExperimentExceptions.ExperimentConcurrencyException;
import com.plataformadecisao.controlplane.experiment.domain.exception.ExperimentExceptions.ExperimentIdempotencyConflictException;
import com.plataformadecisao.controlplane.experiment.domain.exception.ExperimentExceptions.ExperimentInvalidStateException;
import com.plataformadecisao.controlplane.experiment.domain.exception.ExperimentExceptions.ExperimentNotFoundException;
import com.plataformadecisao.controlplane.experiment.domain.exception.ExperimentExceptions.InvalidExperimentConfigException;
import com.plataformadecisao.controlplane.governance.domain.exception.GovernanceExceptions.ChangeRequestInvalidStateException;
import com.plataformadecisao.controlplane.governance.domain.exception.GovernanceExceptions.ChangeRequestNotFoundException;
import com.plataformadecisao.controlplane.governance.domain.exception.GovernanceExceptions.ChangeRequestStaleException;
import com.plataformadecisao.controlplane.governance.domain.exception.GovernanceExceptions.GovernanceForbiddenException;
import com.plataformadecisao.controlplane.governance.domain.exception.GovernanceExceptions.SelfApprovalForbiddenException;
import com.plataformadecisao.controlplane.publication.domain.exception.RollbackSameVersionException;
import com.plataformadecisao.controlplane.regression.domain.exception.RegressionExceptions.DuplicateScenarioNameException;
import com.plataformadecisao.controlplane.regression.domain.exception.RegressionExceptions.InvalidScenarioException;
import com.plataformadecisao.controlplane.regression.domain.exception.RegressionExceptions.RegressionGateFailedException;
import com.plataformadecisao.controlplane.regression.domain.exception.RegressionExceptions.ScenarioConcurrencyException;
import com.plataformadecisao.controlplane.regression.domain.exception.RegressionExceptions.ScenarioNotFoundException;
import com.plataformadecisao.controlplane.engine.domain.exception.EngineAlreadyExistsException;
import com.plataformadecisao.controlplane.engine.domain.exception.EngineConcurrencyException;
import com.plataformadecisao.controlplane.engine.domain.exception.EngineNotFoundException;
import com.plataformadecisao.controlplane.engine.domain.exception.IncompatibleContractChangeException;
import com.plataformadecisao.controlplane.engine.domain.exception.InvalidEngineMetadataException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.InvalidDmnModelException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.InvalidKieEngineMetadataException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnDraftConcurrencyException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnDraftNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnPayloadTooLargeException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnPublishedSnapshotNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieDmnSecurityViolationException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieEngineAlreadyExistsException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieEngineConcurrencyException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieEngineNotFoundException;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.KieIdempotencyConflictException;
import com.plataformadecisao.controlplane.publication.domain.exception.EmptyRuleSetPublicationException;
import com.plataformadecisao.controlplane.publication.domain.exception.IdempotencyConflictException;
import com.plataformadecisao.controlplane.ruleset.domain.exception.RuleDraftConcurrencyException;
import com.plataformadecisao.controlplane.ruleset.domain.exception.RuleDraftNotFoundException;
import com.plataformadecisao.controlplane.sandbox.domain.exception.PublishedSnapshotNotFoundException;
import com.plataformadecisao.core.engine.InvalidEngineContractException;
import com.plataformadecisao.core.engine.InvalidEngineKeyException;
import com.plataformadecisao.core.evaluation.InvalidEvaluationInputException;
import com.plataformadecisao.core.rule.InvalidRuleDefinitionException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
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
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

/**
 * Traduz exceções de domínio e de borda em respostas {@link ProblemDetail} (RFC 9457).
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class GlobalExceptionHandler {

    static final String ERROR_TYPE_BASE = "https://api.plataforma-decisao.local/errors/";
    static final String VALIDATION_CODE = "VALIDATION_ERROR";
    static final String INTERNAL_CODE = "INTERNAL_ERROR";

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    private static final String VALIDATION_SLUG = "validation-error";
    private static final String VALIDATION_TITLE = "Requisição inválida";
    private static final String BUSINESS_SLUG = "business-rule-violation";
    private static final String BUSINESS_TITLE = "Regra de negócio violada";

    private final Clock clock;

    public GlobalExceptionHandler(ObjectProvider<Clock> clockProvider) {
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
        return validation("Um ou mais campos da requisição são inválidos.", violations, request);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ProblemDetail> onUnreadableBody(HttpMessageNotReadableException ex, HttpServletRequest request) {
        return validation("Corpo JSON malformado ou com valores de tipo inválidos.", List.of(), request);
    }

    @ExceptionHandler(InvalidEngineMetadataException.class)
    ResponseEntity<ProblemDetail> onInvalidMetadata(InvalidEngineMetadataException ex, HttpServletRequest request) {
        return build(HttpStatus.BAD_REQUEST, VALIDATION_SLUG, VALIDATION_TITLE, ex.getMessage(), ex.getCode(),
            List.of(new FieldViolationResponse(ex.getField(), ex.getMessage())), request);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<ProblemDetail> onTypeMismatch(MethodArgumentTypeMismatchException ex, HttpServletRequest request) {
        String detail = "Valor inválido para o parâmetro '%s'.".formatted(ex.getName());
        return validation(detail, List.of(new FieldViolationResponse(ex.getName(), detail)), request);
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    ResponseEntity<ProblemDetail> onMissingParameter(
        MissingServletRequestParameterException ex,
        HttpServletRequest request
    ) {
        String detail = "Parâmetro obrigatório '%s' ausente.".formatted(ex.getParameterName());
        return validation(detail, List.of(new FieldViolationResponse(ex.getParameterName(), detail)), request);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    ResponseEntity<ProblemDetail> onConstraintViolation(ConstraintViolationException ex, HttpServletRequest request) {
        List<FieldViolationResponse> violations = ex.getConstraintViolations().stream()
            .map(v -> new FieldViolationResponse(String.valueOf(v.getPropertyPath()), v.getMessage()))
            .toList();
        return validation("Um ou mais parâmetros da requisição são inválidos.", violations, request);
    }

    @ExceptionHandler(EngineNotFoundException.class)
    ResponseEntity<ProblemDetail> onNotFound(EngineNotFoundException ex, HttpServletRequest request) {
        return build(HttpStatus.NOT_FOUND, "engine-not-found", "Motor de decisão não encontrado",
            ex.getMessage(), ex.getCode(), List.of(), request);
    }

    @ExceptionHandler(EngineAlreadyExistsException.class)
    ResponseEntity<ProblemDetail> onAlreadyExists(EngineAlreadyExistsException ex, HttpServletRequest request) {
        return build(HttpStatus.CONFLICT, "engine-already-exists", "Conflito de cadastro de motor",
            ex.getMessage(), ex.getCode(),
            List.of(new FieldViolationResponse("engineKey", ex.getMessage())), request);
    }

    @ExceptionHandler(EngineConcurrencyException.class)
    ResponseEntity<ProblemDetail> onConcurrency(EngineConcurrencyException ex, HttpServletRequest request) {
        return build(HttpStatus.CONFLICT, "optimistic-lock-conflict", "Conflito de concorrência otimista",
            ex.getMessage(), ex.getCode(),
            List.of(new FieldViolationResponse("version", ex.getMessage())), request);
    }

    @ExceptionHandler(IncompatibleContractChangeException.class)
    ResponseEntity<ProblemDetail> onIncompatibleContract(
        IncompatibleContractChangeException ex,
        HttpServletRequest request
    ) {
        List<FieldViolationResponse> errors = ex.getViolations().stream()
            .map(v -> new FieldViolationResponse(v.field(), v.message()))
            .toList();
        return build(HttpStatus.CONFLICT, "incompatible-contract-change", "Alteração incompatível de contrato",
            ex.getMessage(), ex.getCode(), errors, request);
    }

    @ExceptionHandler(InvalidEngineKeyException.class)
    ResponseEntity<ProblemDetail> onInvalidKey(InvalidEngineKeyException ex, HttpServletRequest request) {
        return build(HttpStatus.UNPROCESSABLE_CONTENT, BUSINESS_SLUG, BUSINESS_TITLE, ex.getMessage(), ex.getCode(),
            List.of(new FieldViolationResponse("engineKey", ex.getMessage())), request);
    }

    @ExceptionHandler(InvalidEngineContractException.class)
    ResponseEntity<ProblemDetail> onInvalidContract(InvalidEngineContractException ex, HttpServletRequest request) {
        return build(HttpStatus.UNPROCESSABLE_CONTENT, BUSINESS_SLUG, BUSINESS_TITLE, ex.getMessage(), ex.getCode(),
            List.of(new FieldViolationResponse(ex.getField(), ex.getMessage())), request);
    }

    @ExceptionHandler(InvalidKieEngineMetadataException.class)
    ResponseEntity<ProblemDetail> onInvalidKieMetadata(
        InvalidKieEngineMetadataException ex,
        HttpServletRequest request
    ) {
        return build(HttpStatus.BAD_REQUEST, VALIDATION_SLUG, VALIDATION_TITLE, ex.getMessage(), ex.getCode(),
            List.of(new FieldViolationResponse(ex.getField(), ex.getMessage())), request);
    }

    @ExceptionHandler(KieEngineNotFoundException.class)
    ResponseEntity<ProblemDetail> onKieNotFound(KieEngineNotFoundException ex, HttpServletRequest request) {
        return build(HttpStatus.NOT_FOUND, "kie-engine-not-found", "Motor DMN (KIE) não encontrado",
            ex.getMessage(), ex.getCode(), List.of(), request);
    }

    @ExceptionHandler(KieEngineAlreadyExistsException.class)
    ResponseEntity<ProblemDetail> onKieAlreadyExists(
        KieEngineAlreadyExistsException ex,
        HttpServletRequest request
    ) {
        return build(HttpStatus.CONFLICT, "kie-engine-already-exists", "Conflito de cadastro de motor DMN (KIE)",
            ex.getMessage(), ex.getCode(),
            List.of(new FieldViolationResponse("engineKey", ex.getMessage())), request);
    }

    @ExceptionHandler(KieEngineConcurrencyException.class)
    ResponseEntity<ProblemDetail> onKieConcurrency(KieEngineConcurrencyException ex, HttpServletRequest request) {
        return build(HttpStatus.CONFLICT, "optimistic-lock-conflict", "Conflito de concorrência otimista",
            ex.getMessage(), ex.getCode(),
            List.of(new FieldViolationResponse("version", ex.getMessage())), request);
    }

    @ExceptionHandler(KieDmnDraftNotFoundException.class)
    ResponseEntity<ProblemDetail> onKieDraftNotFound(KieDmnDraftNotFoundException ex, HttpServletRequest request) {
        return build(HttpStatus.NOT_FOUND, "kie-draft-not-found", "Rascunho DMN não encontrado",
            ex.getMessage(), ex.getCode(), List.of(), request);
    }

    @ExceptionHandler(KieDmnPublishedSnapshotNotFoundException.class)
    ResponseEntity<ProblemDetail> onKieSnapshotNotFound(
        KieDmnPublishedSnapshotNotFoundException ex,
        HttpServletRequest request
    ) {
        return build(HttpStatus.NOT_FOUND, "kie-snapshot-not-found", "Snapshot DMN publicado não encontrado",
            ex.getMessage(), ex.getCode(), List.of(), request);
    }

    @ExceptionHandler(KieIdempotencyConflictException.class)
    ResponseEntity<ProblemDetail> onKieIdempotencyConflict(
        KieIdempotencyConflictException ex,
        HttpServletRequest request
    ) {
        return build(HttpStatus.CONFLICT, "idempotency-conflict", "Conflito de idempotência",
            ex.getMessage(), ex.getCode(),
            List.of(new FieldViolationResponse("Idempotency-Key", ex.getMessage())), request);
    }

    @ExceptionHandler(KieDmnDraftConcurrencyException.class)
    ResponseEntity<ProblemDetail> onKieDraftConcurrency(
        KieDmnDraftConcurrencyException ex,
        HttpServletRequest request
    ) {
        return build(HttpStatus.CONFLICT, "optimistic-lock-conflict", "Conflito de concorrência otimista",
            ex.getMessage(), ex.getCode(),
            List.of(new FieldViolationResponse("version", ex.getMessage())), request);
    }

    @ExceptionHandler(KieDmnPayloadTooLargeException.class)
    ResponseEntity<ProblemDetail> onKiePayloadTooLarge(
        KieDmnPayloadTooLargeException ex,
        HttpServletRequest request
    ) {
        return build(HttpStatus.BAD_REQUEST, "dmn-payload-too-large", "Payload DMN acima do limite permitido",
            ex.getMessage(), ex.getCode(),
            List.of(new FieldViolationResponse("dmnXml", ex.getMessage())), request);
    }

    @ExceptionHandler(KieDmnSecurityViolationException.class)
    ResponseEntity<ProblemDetail> onKieSecurityViolation(
        KieDmnSecurityViolationException ex,
        HttpServletRequest request
    ) {
        return build(HttpStatus.BAD_REQUEST, "dmn-security-violation", "Violação de segurança XML (anti-XXE)",
            ex.getMessage(), ex.getCode(),
            List.of(new FieldViolationResponse("dmnXml", ex.getMessage())), request);
    }

    @ExceptionHandler(InvalidDmnModelException.class)
    ResponseEntity<ProblemDetail> onInvalidDmnModel(InvalidDmnModelException ex, HttpServletRequest request) {
        List<FieldViolationResponse> errors = ex.getDiagnostics().stream()
            .map(diag -> new FieldViolationResponse("dmnXml", diag))
            .toList();
        return build(HttpStatus.UNPROCESSABLE_CONTENT, BUSINESS_SLUG, "Modelo DMN inválido",
            ex.getMessage(), ex.getCode(), errors, request);
    }

    @ExceptionHandler(RuleDraftNotFoundException.class)
    ResponseEntity<ProblemDetail> onDraftNotFound(RuleDraftNotFoundException ex, HttpServletRequest request) {
        return build(HttpStatus.NOT_FOUND, "draft-not-found", "Rascunho de regras não encontrado",
            ex.getMessage(), ex.getCode(), List.of(), request);
    }

    @ExceptionHandler(RuleDraftConcurrencyException.class)
    ResponseEntity<ProblemDetail> onDraftConcurrency(RuleDraftConcurrencyException ex, HttpServletRequest request) {
        return build(HttpStatus.CONFLICT, "optimistic-lock-conflict", "Conflito de concorrência otimista",
            ex.getMessage(), ex.getCode(),
            List.of(new FieldViolationResponse("version", ex.getMessage())), request);
    }

    @ExceptionHandler(InvalidRuleDefinitionException.class)
    ResponseEntity<ProblemDetail> onInvalidRuleDefinition(
        InvalidRuleDefinitionException ex,
        HttpServletRequest request
    ) {
        return build(HttpStatus.UNPROCESSABLE_CONTENT, BUSINESS_SLUG, BUSINESS_TITLE, ex.getMessage(), ex.getCode(),
            List.of(new FieldViolationResponse(ex.getField(), ex.getMessage())), request);
    }

    @ExceptionHandler(PublishedSnapshotNotFoundException.class)
    ResponseEntity<ProblemDetail> onSnapshotNotFound(
        PublishedSnapshotNotFoundException ex,
        HttpServletRequest request
    ) {
        return build(HttpStatus.NOT_FOUND, "snapshot-not-found", "Snapshot publicado não encontrado",
            ex.getMessage(), ex.getCode(), List.of(), request);
    }

    @ExceptionHandler(EmptyRuleSetPublicationException.class)
    ResponseEntity<ProblemDetail> onEmptyRuleSetPublication(
        EmptyRuleSetPublicationException ex,
        HttpServletRequest request
    ) {
        return build(HttpStatus.UNPROCESSABLE_CONTENT, BUSINESS_SLUG, BUSINESS_TITLE,
            ex.getMessage(), ex.getCode(), List.of(new FieldViolationResponse("rules", ex.getMessage())), request);
    }

    @ExceptionHandler(IdempotencyConflictException.class)
    ResponseEntity<ProblemDetail> onIdempotencyConflict(
        IdempotencyConflictException ex,
        HttpServletRequest request
    ) {
        return build(HttpStatus.CONFLICT, "idempotency-conflict", "Conflito de idempotência",
            ex.getMessage(), ex.getCode(),
            List.of(new FieldViolationResponse("Idempotency-Key", ex.getMessage())), request);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    ResponseEntity<ProblemDetail> onMethodNotSupported(
        HttpRequestMethodNotSupportedException ex,
        HttpServletRequest request
    ) {
        String detail = "Método HTTP '%s' não suportado para este recurso imutável.".formatted(ex.getMethod());
        return build(HttpStatus.METHOD_NOT_ALLOWED, "method-not-allowed", "Método não permitido",
            detail, "METHOD_NOT_ALLOWED", List.of(), request);
    }

    @ExceptionHandler(InvalidEvaluationInputException.class)
    ResponseEntity<ProblemDetail> onInvalidEvaluationInput(
        InvalidEvaluationInputException ex,
        HttpServletRequest request
    ) {
        List<FieldViolationResponse> errors = ex.getViolations().stream()
            .map(v -> new FieldViolationResponse(v.field(), v.message()))
            .toList();
        return build(HttpStatus.UNPROCESSABLE_CONTENT, BUSINESS_SLUG, "Payload de entrada inválido",
            ex.getMessage(), ex.getCode(), errors, request);
    }

    @ExceptionHandler(RollbackSameVersionException.class)
    ResponseEntity<ProblemDetail> onRollbackSameVersion(RollbackSameVersionException ex, HttpServletRequest request) {
        return build(HttpStatus.UNPROCESSABLE_CONTENT, BUSINESS_SLUG, BUSINESS_TITLE, ex.getMessage(), ex.getCode(), List.of(), request);
    }

    @ExceptionHandler(StaticAnalysisBlockedException.class)
    ResponseEntity<ProblemDetail> onStaticAnalysisBlocked(StaticAnalysisBlockedException ex, HttpServletRequest request) {
        List<FieldViolationResponse> errors = ex.getFindings().stream()
            .map(f -> new FieldViolationResponse(
                f.targetId() != null ? f.targetId() : (f.fieldName() != null ? f.fieldName() : f.findingType().name()),
                f.message()
            ))
            .toList();
        return build(HttpStatus.UNPROCESSABLE_CONTENT, "static-analysis-blocked", "Publicação bloqueada pela análise estática",
            ex.getMessage(), ex.getCode(), errors, request);
    }

    @ExceptionHandler(RegressionGateFailedException.class)
    ResponseEntity<ProblemDetail> onRegressionGateFailed(RegressionGateFailedException ex, HttpServletRequest request) {
        return build(HttpStatus.UNPROCESSABLE_CONTENT, "regression-gate-failed", "Gate de regressão reprovado",
            ex.getMessage(), ex.getCode(), List.of(), request);
    }

    @ExceptionHandler(ScenarioNotFoundException.class)
    ResponseEntity<ProblemDetail> onScenarioNotFound(ScenarioNotFoundException ex, HttpServletRequest request) {
        return build(HttpStatus.NOT_FOUND, "scenario-not-found", "Cenário de teste não encontrado",
            ex.getMessage(), ex.getCode(), List.of(), request);
    }

    @ExceptionHandler(DuplicateScenarioNameException.class)
    ResponseEntity<ProblemDetail> onDuplicateScenario(DuplicateScenarioNameException ex, HttpServletRequest request) {
        return build(HttpStatus.CONFLICT, "duplicate-scenario", "Cenário duplicado",
            ex.getMessage(), ex.getCode(), List.of(new FieldViolationResponse("name", ex.getMessage())), request);
    }

    @ExceptionHandler(ScenarioConcurrencyException.class)
    ResponseEntity<ProblemDetail> onScenarioConcurrency(ScenarioConcurrencyException ex, HttpServletRequest request) {
        return build(HttpStatus.CONFLICT, "optimistic-lock-conflict", "Conflito de concorrência otimista",
            ex.getMessage(), ex.getCode(), List.of(new FieldViolationResponse("version", ex.getMessage())), request);
    }

    @ExceptionHandler(InvalidScenarioException.class)
    ResponseEntity<ProblemDetail> onInvalidScenario(InvalidScenarioException ex, HttpServletRequest request) {
        HttpStatus status = switch (ex.getCode()) {
            case "DMN_SECURITY_VIOLATION", "VALIDATION_ERROR" -> HttpStatus.BAD_REQUEST;
            case "SCENARIO_PAYLOAD_TOO_LARGE" -> HttpStatus.CONTENT_TOO_LARGE;
            default -> HttpStatus.UNPROCESSABLE_CONTENT;
        };
        return build(status, BUSINESS_SLUG, "Cenário inválido", ex.getMessage(), ex.getCode(), List.of(), request);
    }

    @ExceptionHandler(SelfApprovalForbiddenException.class)
    ResponseEntity<ProblemDetail> onSelfApproval(SelfApprovalForbiddenException ex, HttpServletRequest request) {
        return build(HttpStatus.FORBIDDEN, "self-approval-forbidden", "Autoaprovação proibida",
            ex.getMessage(), ex.getCode(), List.of(), request);
    }

    @ExceptionHandler(GovernanceForbiddenException.class)
    ResponseEntity<ProblemDetail> onGovernanceForbidden(GovernanceForbiddenException ex, HttpServletRequest request) {
        return build(HttpStatus.FORBIDDEN, "forbidden", "Acesso negado",
            ex.getMessage(), ex.getCode(), List.of(), request);
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ProblemDetail> onAccessDenied(AccessDeniedException ex, HttpServletRequest request) {
        return build(HttpStatus.FORBIDDEN, "forbidden", "Acesso negado",
            "Permissão insuficiente para executar esta operação.", "FORBIDDEN", List.of(), request);
    }

    @ExceptionHandler(ChangeRequestNotFoundException.class)
    ResponseEntity<ProblemDetail> onChangeRequestNotFound(ChangeRequestNotFoundException ex, HttpServletRequest request) {
        return build(HttpStatus.NOT_FOUND, "change-request-not-found", "Solicitação de mudança não encontrada",
            ex.getMessage(), ex.getCode(), List.of(), request);
    }

    @ExceptionHandler(ChangeRequestStaleException.class)
    ResponseEntity<ProblemDetail> onChangeRequestStale(ChangeRequestStaleException ex, HttpServletRequest request) {
        return build(HttpStatus.CONFLICT, "change-request-stale", "Solicitação desatualizada",
            ex.getMessage(), ex.getCode(), List.of(), request);
    }

    @ExceptionHandler(ChangeRequestInvalidStateException.class)
    ResponseEntity<ProblemDetail> onChangeRequestInvalidState(ChangeRequestInvalidStateException ex, HttpServletRequest request) {
        return build(HttpStatus.CONFLICT, "invalid-state", "Estado inválido",
            ex.getMessage(), ex.getCode(), List.of(), request);
    }

    @ExceptionHandler(AuditRecordNotFoundException.class)
    ResponseEntity<ProblemDetail> onAuditNotFound(AuditRecordNotFoundException ex, HttpServletRequest request) {
        return build(HttpStatus.NOT_FOUND, "audit-record-not-found", "Registro de auditoria não encontrado",
            ex.getMessage(), ex.getCode(), List.of(), request);
    }

    @ExceptionHandler(InvalidAuditQueryException.class)
    ResponseEntity<ProblemDetail> onInvalidAuditQuery(InvalidAuditQueryException ex, HttpServletRequest request) {
        return build(HttpStatus.BAD_REQUEST, VALIDATION_SLUG, VALIDATION_TITLE,
            ex.getMessage(), ex.getCode(), List.of(), request);
    }

    @ExceptionHandler(InvalidAuditPolicyException.class)
    ResponseEntity<ProblemDetail> onInvalidAuditPolicy(InvalidAuditPolicyException ex, HttpServletRequest request) {
        return build(HttpStatus.UNPROCESSABLE_CONTENT, BUSINESS_SLUG, BUSINESS_TITLE,
            ex.getMessage(), ex.getCode(), List.of(), request);
    }

    @ExceptionHandler(ExperimentNotFoundException.class)
    ResponseEntity<ProblemDetail> onExperimentNotFound(ExperimentNotFoundException ex, HttpServletRequest request) {
        return build(HttpStatus.NOT_FOUND, "experiment-not-found", "Experimento não encontrado",
            ex.getMessage(), ex.getCode(), List.of(), request);
    }

    @ExceptionHandler({ExperimentAlreadyActiveException.class, ActiveExperimentConflictException.class})
    ResponseEntity<ProblemDetail> onExperimentConflict(RuntimeException ex, HttpServletRequest request) {
        String code = ex instanceof ExperimentAlreadyActiveException e ? e.getCode() : ((ActiveExperimentConflictException) ex).getCode();
        return build(HttpStatus.CONFLICT, "experiment-conflict", "Conflito de experimento ativo",
            ex.getMessage(), code, List.of(), request);
    }

    @ExceptionHandler(ExperimentConcurrencyException.class)
    ResponseEntity<ProblemDetail> onExperimentConcurrency(ExperimentConcurrencyException ex, HttpServletRequest request) {
        return build(HttpStatus.CONFLICT, "optimistic-lock-conflict", "Conflito de concorrência otimista",
            ex.getMessage(), ex.getCode(), List.of(), request);
    }

    @ExceptionHandler(ExperimentInvalidStateException.class)
    ResponseEntity<ProblemDetail> onExperimentInvalidState(ExperimentInvalidStateException ex, HttpServletRequest request) {
        return build(HttpStatus.CONFLICT, "invalid-state", "Estado inválido do experimento",
            ex.getMessage(), ex.getCode(), List.of(), request);
    }

    @ExceptionHandler(ExperimentIdempotencyConflictException.class)
    ResponseEntity<ProblemDetail> onExperimentIdempotency(ExperimentIdempotencyConflictException ex, HttpServletRequest request) {
        return build(HttpStatus.CONFLICT, "idempotency-conflict", "Conflito de idempotência",
            ex.getMessage(), ex.getCode(), List.of(), request);
    }

    @ExceptionHandler(InvalidExperimentConfigException.class)
    ResponseEntity<ProblemDetail> onInvalidExperimentConfig(InvalidExperimentConfigException ex, HttpServletRequest request) {
        return build(HttpStatus.UNPROCESSABLE_CONTENT, BUSINESS_SLUG, "Configuração de experimento inválida",
            ex.getMessage(), ex.getCode(), List.of(), request);
    }

    @ExceptionHandler(BacktestNotFoundException.class)
    ResponseEntity<ProblemDetail> onBacktestNotFound(BacktestNotFoundException ex, HttpServletRequest request) {
        return build(HttpStatus.NOT_FOUND, "backtest-not-found", "Job de backtesting não encontrado",
            ex.getMessage(), ex.getCode(), List.of(), request);
    }

    @ExceptionHandler(BacktestFileTooLargeException.class)
    ResponseEntity<ProblemDetail> onBacktestFileTooLarge(BacktestFileTooLargeException ex, HttpServletRequest request) {
        return build(HttpStatus.CONTENT_TOO_LARGE, "backtest-file-too-large", "Arquivo acima do limite permitido",
            ex.getMessage(), ex.getCode(), List.of(), request);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ResponseEntity<ProblemDetail> onMaxUploadSize(MaxUploadSizeExceededException ex, HttpServletRequest request) {
        return build(HttpStatus.CONTENT_TOO_LARGE, "backtest-file-too-large", "Arquivo acima do limite permitido",
            "Tamanho máximo de upload excedido (RN-024).", "BACKTEST_FILE_TOO_LARGE", List.of(), request);
    }

    @ExceptionHandler({BacktestRowLimitExceededException.class, InvalidBacktestConfigException.class})
    ResponseEntity<ProblemDetail> onBacktestConfigError(RuntimeException ex, HttpServletRequest request) {
        String code = ex instanceof BacktestRowLimitExceededException e ? e.getCode() : ((InvalidBacktestConfigException) ex).getCode();
        return build(HttpStatus.UNPROCESSABLE_CONTENT, BUSINESS_SLUG, "Configuração de backtesting inválida",
            ex.getMessage(), code, List.of(), request);
    }

    @ExceptionHandler(BacktestInvalidStateException.class)
    ResponseEntity<ProblemDetail> onBacktestInvalidState(BacktestInvalidStateException ex, HttpServletRequest request) {
        return build(HttpStatus.CONFLICT, "invalid-state", "Estado inválido do backtesting",
            ex.getMessage(), ex.getCode(), List.of(), request);
    }

    @ExceptionHandler(InvalidDriftPolicyException.class)
    ResponseEntity<ProblemDetail> onInvalidDriftPolicy(InvalidDriftPolicyException ex, HttpServletRequest request) {
        return build(HttpStatus.UNPROCESSABLE_CONTENT, BUSINESS_SLUG, "Política de drift inválida",
            ex.getMessage(), ex.getCode(), List.of(), request);
    }

    @ExceptionHandler(InvalidAnalyticsQueryException.class)
    ResponseEntity<ProblemDetail> onInvalidAnalyticsQuery(InvalidAnalyticsQueryException ex, HttpServletRequest request) {
        return build(HttpStatus.BAD_REQUEST, VALIDATION_SLUG, VALIDATION_TITLE,
            ex.getMessage(), ex.getCode(), List.of(), request);
    }

    @ExceptionHandler(DriftAlertNotFoundException.class)
    ResponseEntity<ProblemDetail> onDriftAlertNotFound(DriftAlertNotFoundException ex, HttpServletRequest request) {
        return build(HttpStatus.NOT_FOUND, "drift-alert-not-found", "Alerta de drift não encontrado",
            ex.getMessage(), ex.getCode(), List.of(), request);
    }

    @ExceptionHandler(DriftAlertInvalidStateException.class)
    ResponseEntity<ProblemDetail> onDriftAlertInvalidState(DriftAlertInvalidStateException ex, HttpServletRequest request) {
        return build(HttpStatus.CONFLICT, "invalid-state", "Estado inválido do alerta",
            ex.getMessage(), ex.getCode(), List.of(), request);
    }

    @ExceptionHandler(ConnectorNotFoundException.class)
    ResponseEntity<ProblemDetail> onConnectorNotFound(ConnectorNotFoundException ex, HttpServletRequest request) {
        return build(HttpStatus.NOT_FOUND, "connector-not-found", "Conector não encontrado",
            ex.getMessage(), ex.getCode(), List.of(), request);
    }

    @ExceptionHandler({ConnectorAlreadyExistsException.class, ConnectorConcurrencyException.class, ConnectorInUseException.class})
    ResponseEntity<ProblemDetail> onConnectorConflict(RuntimeException ex, HttpServletRequest request) {
        String code = ex instanceof ConnectorAlreadyExistsException e ? e.getCode()
            : (ex instanceof ConnectorConcurrencyException e ? e.getCode() : ((ConnectorInUseException) ex).getCode());
        return build(HttpStatus.CONFLICT, "connector-conflict", "Conflito de conector",
            ex.getMessage(), code, List.of(), request);
    }

    @ExceptionHandler({SsrfPolicyViolationException.class, InvalidConnectorException.class, InvalidBindingException.class})
    ResponseEntity<ProblemDetail> onConnectorValidation(RuntimeException ex, HttpServletRequest request) {
        String code = ex instanceof SsrfPolicyViolationException e ? e.getCode()
            : (ex instanceof InvalidConnectorException e ? e.getCode() : ((InvalidBindingException) ex).getCode());
        return build(HttpStatus.UNPROCESSABLE_CONTENT, BUSINESS_SLUG, "Política de conector violada",
            ex.getMessage(), code, List.of(), request);
    }

    @ExceptionHandler({TenantNotFoundException.class, MlModelNotFoundException.class, PromotionBundleNotFoundException.class, GitOpsConfigNotFoundException.class})
    ResponseEntity<ProblemDetail> onOnda4NotFound(RuntimeException ex, HttpServletRequest request) {
        String code = ex instanceof TenantNotFoundException e ? e.getCode()
            : (ex instanceof MlModelNotFoundException e ? e.getCode()
            : (ex instanceof PromotionBundleNotFoundException e ? e.getCode() : ((GitOpsConfigNotFoundException) ex).getCode()));
        return build(HttpStatus.NOT_FOUND, "resource-not-found", "Recurso não encontrado", ex.getMessage(), code, List.of(), request);
    }

    @ExceptionHandler({TenantAlreadyExistsException.class, MlModelAlreadyExistsException.class, MlModelInUseException.class})
    ResponseEntity<ProblemDetail> onOnda4Conflict(RuntimeException ex, HttpServletRequest request) {
        String code = ex instanceof TenantAlreadyExistsException e ? e.getCode()
            : (ex instanceof MlModelAlreadyExistsException e ? e.getCode() : ((MlModelInUseException) ex).getCode());
        return build(HttpStatus.CONFLICT, "resource-conflict", "Conflito de recurso", ex.getMessage(), code, List.of(), request);
    }

    @ExceptionHandler(TenantAccessDeniedException.class)
    ResponseEntity<ProblemDetail> onTenantAccessDenied(TenantAccessDeniedException ex, HttpServletRequest request) {
        return build(HttpStatus.FORBIDDEN, "tenant-access-denied", "Acesso ao tenant negado", ex.getMessage(), ex.getCode(), List.of(), request);
    }

    @ExceptionHandler(InvalidTenantException.class)
    ResponseEntity<ProblemDetail> onInvalidTenant(InvalidTenantException ex, HttpServletRequest request) {
        return build(HttpStatus.BAD_REQUEST, VALIDATION_SLUG, VALIDATION_TITLE, ex.getMessage(), ex.getCode(), List.of(), request);
    }

    @ExceptionHandler(MlArtifactTooLargeException.class)
    ResponseEntity<ProblemDetail> onMlArtifactTooLarge(MlArtifactTooLargeException ex, HttpServletRequest request) {
        return build(HttpStatus.CONTENT_TOO_LARGE, "model-artifact-too-large", "Artefato ML acima do limite", ex.getMessage(), ex.getCode(), List.of(), request);
    }

    @ExceptionHandler({
        InvalidMlArtifactException.class, InvalidMlBindingException.class,
        InvalidCounterfactualRequestException.class, InvalidBundleSignatureException.class,
        BundleChecksumMismatchException.class, MissingBundleDependencyException.class,
        InvalidGitOpsConfigException.class
    })
    ResponseEntity<ProblemDetail> onOnda4Unprocessable(RuntimeException ex, HttpServletRequest request) {
        String code = ex instanceof InvalidMlArtifactException e ? e.getCode()
            : (ex instanceof InvalidMlBindingException e ? e.getCode()
            : (ex instanceof InvalidCounterfactualRequestException e ? e.getCode()
            : (ex instanceof InvalidBundleSignatureException e ? e.getCode()
            : (ex instanceof BundleChecksumMismatchException e ? e.getCode()
            : (ex instanceof MissingBundleDependencyException e ? e.getCode() : ((InvalidGitOpsConfigException) ex).getCode())))));
        return build(HttpStatus.UNPROCESSABLE_CONTENT, BUSINESS_SLUG, "Regra de negócio violada", ex.getMessage(), code, List.of(), request);
    }

    @ExceptionHandler(InvalidWebhookSignatureException.class)
    ResponseEntity<ProblemDetail> onInvalidWebhookSignature(InvalidWebhookSignatureException ex, HttpServletRequest request) {
        return build(HttpStatus.UNAUTHORIZED, "invalid-webhook-signature", "Assinatura de webhook inválida", ex.getMessage(), ex.getCode(), List.of(), request);
    }

    @ExceptionHandler(AiRateLimitExceededException.class)
    ResponseEntity<ProblemDetail> onAiRateLimit(AiRateLimitExceededException ex, HttpServletRequest request) {
        return build(HttpStatus.TOO_MANY_REQUESTS, "rate-limit-exceeded", "Limite de taxa excedido", ex.getMessage(), ex.getCode(), List.of(), request);
    }

    @ExceptionHandler({AiProviderDisabledException.class, AiProviderUnavailableException.class})
    ResponseEntity<ProblemDetail> onAiUnavailable(RuntimeException ex, HttpServletRequest request) {
        String code = ex instanceof AiProviderDisabledException e ? e.getCode() : ((AiProviderUnavailableException) ex).getCode();
        return build(HttpStatus.SERVICE_UNAVAILABLE, "ai-unavailable", "Assistente IA indisponível", ex.getMessage(), code, List.of(), request);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<ProblemDetail> onIllegalArgument(IllegalArgumentException ex, HttpServletRequest request) {
        return validation(ex.getMessage(), List.of(), request);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ProblemDetail> onUnexpected(Exception ex, HttpServletRequest request) {
        log.error("Erro inesperado ao processar {} {}", request.getMethod(), request.getRequestURI(), ex);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, "internal-server-error", "Erro interno do servidor",
            "Ocorreu um erro interno inesperado ao processar a solicitação.", INTERNAL_CODE, List.of(), request);
    }

    private ResponseEntity<ProblemDetail> validation(
        String detail,
        List<FieldViolationResponse> violations,
        HttpServletRequest request
    ) {
        return build(HttpStatus.BAD_REQUEST, VALIDATION_SLUG, VALIDATION_TITLE, detail, VALIDATION_CODE,
            violations, request);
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
