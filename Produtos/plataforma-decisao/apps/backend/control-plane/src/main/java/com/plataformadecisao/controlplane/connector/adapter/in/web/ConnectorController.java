package com.plataformadecisao.controlplane.connector.adapter.in.web;

import com.plataformadecisao.controlplane.connector.application.service.ConnectorBindingService;
import com.plataformadecisao.controlplane.connector.application.service.ConnectorConnectivityTestService;
import com.plataformadecisao.controlplane.connector.application.service.ConnectorManagementService;
import com.plataformadecisao.controlplane.connector.domain.exception.ConnectorExceptions;
import com.plataformadecisao.controlplane.connector.domain.model.ConnectorTestResult;
import com.plataformadecisao.controlplane.connector.domain.model.ManagedConnector;
import com.plataformadecisao.controlplane.engine.adapter.in.web.dto.PagedResponse;
import com.plataformadecisao.core.enrichment.ConnectorAuthType;
import com.plataformadecisao.core.enrichment.ConnectorBinding;
import com.plataformadecisao.core.enrichment.ConnectorDefinition;
import com.plataformadecisao.core.enrichment.ConnectorHttpMethod;
import com.plataformadecisao.core.enrichment.FallbackPolicy;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@RestController
public class ConnectorController {

    private final ConnectorManagementService managementService;
    private final ConnectorBindingService bindingService;
    private final ConnectorConnectivityTestService testService;

    public ConnectorController(
            ConnectorManagementService managementService,
            ConnectorBindingService bindingService,
            ConnectorConnectivityTestService testService
    ) {
        this.managementService = managementService;
        this.bindingService = bindingService;
        this.testService = testService;
    }

    public record ConnectorRequest(
            String connectorKey,
            String name,
            String baseUrl,
            String pathTemplate,
            ConnectorHttpMethod httpMethod,
            ConnectorAuthType authType,
            String secretEnvVarName,
            Integer timeoutMs,
            Integer cacheTtlSeconds,
            FallbackPolicy fallbackPolicy,
            Map<String, Object> defaultValues,
            Map<String, String> requestMapping,
            Map<String, String> responseMapping,
            Long version
    ) {}

    public record ConnectorResponse(
            String id,
            String connectorKey,
            String name,
            String baseUrl,
            String pathTemplate,
            String httpMethod,
            String authType,
            String secretEnvVarName,
            int timeoutMs,
            int cacheTtlSeconds,
            String fallbackPolicy,
            Map<String, Object> defaultValues,
            Map<String, String> requestMapping,
            Map<String, String> responseMapping,
            long configVersion,
            String dispatchStatus,
            Long version,
            Instant createdAt,
            Instant updatedAt
    ) {}

    public record TestConnectorRequest(Map<String, Object> sampleInput) {}

    public record ReplaceBindingsRequest(List<ConnectorBinding> bindings) {}

    @PostMapping("/api/v1/connectors")
    public ResponseEntity<ConnectorResponse> create(@RequestBody ConnectorRequest request) {
        ConnectorDefinition def = toDefinition(request.connectorKey(), request);
        ManagedConnector created = managementService.create(def);
        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(created));
    }

    @GetMapping("/api/v1/connectors")
    public PagedResponse<ConnectorResponse> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String search
    ) {
        List<ConnectorResponse> items = managementService.list(search, page, size).stream()
                .map(this::toResponse)
                .toList();
        long total = managementService.count(search);
        int totalPages = size <= 0 ? 0 : (int) Math.ceil((double) total / size);
        return new PagedResponse<>(items, page, size, total, totalPages);
    }

    @GetMapping("/api/v1/connectors/{connectorKey}")
    public ConnectorResponse get(@PathVariable String connectorKey) {
        return toResponse(managementService.get(connectorKey));
    }

    @PutMapping("/api/v1/connectors/{connectorKey}")
    public ConnectorResponse update(@PathVariable String connectorKey, @RequestBody ConnectorRequest request) {
        if (request.version() == null) {
            throw new ConnectorExceptions.InvalidConnectorException("version é obrigatória para atualização.");
        }
        String key = request.connectorKey() == null ? connectorKey : request.connectorKey();
        ConnectorDefinition def = toDefinition(key, request);
        return toResponse(managementService.update(connectorKey, def, request.version()));
    }

    @DeleteMapping("/api/v1/connectors/{connectorKey}")
    public ResponseEntity<Void> delete(@PathVariable String connectorKey) {
        managementService.delete(connectorKey);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/v1/connectors/{connectorKey}/test")
    public ConnectorTestResult test(@PathVariable String connectorKey, @RequestBody(required = false) TestConnectorRequest req) {
        return testService.testConnector(connectorKey, req == null ? Map.of() : req.sampleInput());
    }

    @GetMapping("/api/v1/engines/{engineKey}/connectors")
    public List<ConnectorBinding> getNativeBindings(@PathVariable String engineKey) {
        return bindingService.getBindings("NATIVE", engineKey);
    }

    @PutMapping("/api/v1/engines/{engineKey}/connectors")
    public List<ConnectorBinding> replaceNativeBindings(@PathVariable String engineKey, @RequestBody ReplaceBindingsRequest req) {
        return bindingService.replaceBindings("NATIVE", engineKey, req == null ? List.of() : req.bindings());
    }

    @GetMapping("/api/v1/kie-engines/{engineKey}/connectors")
    public List<ConnectorBinding> getKieBindings(@PathVariable String engineKey) {
        return bindingService.getBindings("APACHE_KIE_DMN", engineKey);
    }

    @PutMapping("/api/v1/kie-engines/{engineKey}/connectors")
    public List<ConnectorBinding> replaceKieBindings(@PathVariable String engineKey, @RequestBody ReplaceBindingsRequest req) {
        return bindingService.replaceBindings("APACHE_KIE_DMN", engineKey, req == null ? List.of() : req.bindings());
    }

    private ConnectorDefinition toDefinition(String key, ConnectorRequest r) {
        try {
            return new ConnectorDefinition(
                    key,
                    r.name(),
                    r.baseUrl(),
                    r.pathTemplate(),
                    r.httpMethod() == null ? ConnectorHttpMethod.GET : r.httpMethod(),
                    r.authType() == null ? ConnectorAuthType.NONE : r.authType(),
                    r.secretEnvVarName(),
                    r.timeoutMs() == null ? 500 : r.timeoutMs(),
                    r.cacheTtlSeconds() == null ? 60 : r.cacheTtlSeconds(),
                    r.fallbackPolicy() == null ? FallbackPolicy.FAIL_OPEN_DEFAULT : r.fallbackPolicy(),
                    r.defaultValues(),
                    r.requestMapping(),
                    r.responseMapping(),
                    1L
            );
        } catch (IllegalArgumentException ex) {
            throw new ConnectorExceptions.InvalidConnectorException(ex.getMessage());
        }
    }

    private ConnectorResponse toResponse(ManagedConnector c) {
        ConnectorDefinition d = c.definition();
        return new ConnectorResponse(
                c.id(), d.connectorKey(), d.name(), d.baseUrl(), d.pathTemplate(),
                d.httpMethod().name(), d.authType().name(), d.secretEnvVarName(),
                d.timeoutMs(), d.cacheTtlSeconds(), d.fallbackPolicy().name(),
                d.defaultValues(), d.requestMapping(), d.responseMapping(),
                d.configVersion(), c.dispatchStatus().name(), c.version(),
                c.createdAt(), c.updatedAt()
        );
    }
}
