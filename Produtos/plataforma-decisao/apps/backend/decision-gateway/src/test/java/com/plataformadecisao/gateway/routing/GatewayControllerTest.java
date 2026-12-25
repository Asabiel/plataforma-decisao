package com.plataformadecisao.gateway.routing;

import com.plataformadecisao.core.resilience.SimpleCircuitBreaker;
import com.plataformadecisao.gateway.routing.adapter.in.web.GatewayController;
import com.plataformadecisao.gateway.routing.adapter.in.web.GatewayExceptionHandler;
import com.plataformadecisao.gateway.routing.application.GatewayRoutingService;
import com.plataformadecisao.gateway.routing.domain.exception.GatewayExceptions;
import com.plataformadecisao.gateway.routing.domain.model.GatewayEngineType;
import com.plataformadecisao.gateway.routing.domain.model.GatewayForwardResponse;
import com.plataformadecisao.gateway.routing.domain.model.GatewayRouteTarget;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = GatewayController.class)
@Import(GatewayExceptionHandler.class)
class GatewayControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private GatewayRoutingService routingService;

    @Test
    void evaluateForwardsResponseAndHeaders() throws Exception {
        when(routingService.routeEvaluate(eq("NATIVE"), eq("motor-credito"), any(), any(), eq("corr-123")))
                .thenReturn(new GatewayForwardResponse(
                        200, "{\"matched\":true}".getBytes(StandardCharsets.UTF_8),
                        "application/json", "NATIVE:motor-credito", "corr-123"));

        mockMvc.perform(post("/api/v1/gateway/evaluate/NATIVE/motor-credito")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Correlation-Id", "corr-123")
                        .content("{\"input\":{\"score\":750}}"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Gateway-Target-Engine", "NATIVE:motor-credito"))
                .andExpect(header().string("X-Correlation-Id", "corr-123"))
                .andExpect(content().json("{\"matched\":true}"));
    }

    @Test
    void listRoutesReturnsConfiguredRoutes() throws Exception {
        when(routingService.listRoutes()).thenReturn(List.of(
                new GatewayRouteTarget(GatewayEngineType.NATIVE, "motor-credito", URI.create("http://localhost:8081"), "static")));
        when(routingService.getCircuitState(GatewayEngineType.NATIVE, "motor-credito"))
                .thenReturn(SimpleCircuitBreaker.State.CLOSED);

        mockMvc.perform(get("/api/v1/gateway/routes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].engineType").value("NATIVE"))
                .andExpect(jsonPath("$[0].engineKey").value("motor-credito"))
                .andExpect(jsonPath("$[0].circuitState").value("CLOSED"));
    }

    @Test
    void mapsErrorsToProblemDetail() throws Exception {
        when(routingService.routeEvaluate(eq("NATIVE"), eq("missing"), any(), any(), any()))
                .thenThrow(new GatewayExceptions.RouteNotFoundException("não encontrado"));
        when(routingService.routeEvaluate(eq("NATIVE"), eq("big"), any(), any(), any()))
                .thenThrow(new GatewayExceptions.PayloadTooLargeException("grande"));
        when(routingService.routeEvaluate(eq("NATIVE"), eq("open"), any(), any(), any()))
                .thenThrow(new GatewayExceptions.CircuitOpenException("aberto"));

        mockMvc.perform(post("/api/v1/gateway/evaluate/NATIVE/missing").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("GATEWAY_ROUTE_NOT_FOUND"));
        mockMvc.perform(post("/api/v1/gateway/evaluate/NATIVE/big").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isContentTooLarge())
                .andExpect(jsonPath("$.code").value("PAYLOAD_TOO_LARGE"));
        mockMvc.perform(post("/api/v1/gateway/evaluate/NATIVE/open").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("CIRCUIT_OPEN"));
    }
}
