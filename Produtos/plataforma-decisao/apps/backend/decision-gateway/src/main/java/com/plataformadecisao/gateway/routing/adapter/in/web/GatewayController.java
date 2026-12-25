package com.plataformadecisao.gateway.routing.adapter.in.web;

import com.plataformadecisao.gateway.routing.application.GatewayRoutingService;
import com.plataformadecisao.gateway.routing.domain.model.GatewayForwardResponse;
import com.plataformadecisao.gateway.routing.domain.model.GatewayRouteTarget;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/gateway")
public class GatewayController {

    public static final String TARGET_ENGINE_HEADER = "X-Gateway-Target-Engine";
    public static final String CORRELATION_HEADER = "X-Correlation-Id";

    private final GatewayRoutingService routingService;

    public GatewayController(GatewayRoutingService routingService) {
        this.routingService = routingService;
    }

    public record GatewayRouteView(
            String engineType,
            String engineKey,
            String targetUrl,
            String source,
            String circuitState
    ) {}

    @PostMapping(value = "/evaluate/{engineType}/{engineKey}", consumes = MediaType.ALL_VALUE)
    public ResponseEntity<byte[]> evaluate(
            @PathVariable String engineType,
            @PathVariable String engineKey,
            @RequestBody(required = false) byte[] body,
            @RequestHeader(value = HttpHeaders.CONTENT_TYPE, required = false) String contentType,
            @RequestHeader(value = CORRELATION_HEADER, required = false) String correlationId
    ) {
        String resolvedCorrelationId = (correlationId == null || correlationId.isBlank())
                ? UUID.randomUUID().toString()
                : correlationId.trim();

        GatewayForwardResponse response = routingService.routeEvaluate(
                engineType, engineKey, body, contentType, resolvedCorrelationId);

        MediaType mediaType;
        try {
            mediaType = MediaType.parseMediaType(response.contentType());
        } catch (Exception ex) {
            mediaType = MediaType.APPLICATION_JSON;
        }

        return ResponseEntity.status(response.statusCode())
                .contentType(mediaType)
                .header(TARGET_ENGINE_HEADER, response.targetEngine())
                .header(CORRELATION_HEADER, response.correlationId())
                .body(response.body());
    }

    @GetMapping("/routes")
    public List<GatewayRouteView> listRoutes() {
        return routingService.listRoutes().stream()
                .map(this::toView)
                .toList();
    }

    private GatewayRouteView toView(GatewayRouteTarget target) {
        return new GatewayRouteView(
                target.engineType().name(),
                target.engineKey(),
                target.baseUri().toString(),
                target.source(),
                routingService.getCircuitState(target.engineType(), target.engineKey()).name()
        );
    }
}
