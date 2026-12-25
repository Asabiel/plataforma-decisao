package com.plataformadecisao.gateway.routing.adapter.out.http;

import com.plataformadecisao.gateway.routing.domain.exception.GatewayExceptions;
import com.plataformadecisao.gateway.routing.domain.model.GatewayForwardRequest;
import com.plataformadecisao.gateway.routing.domain.model.GatewayForwardResponse;
import com.plataformadecisao.gateway.routing.domain.model.GatewayRouteTarget;
import com.plataformadecisao.gateway.routing.domain.port.UpstreamEvaluationClientPort;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;

/**
 * Cliente HTTP persistente sem redirecionamento automático (Virtual Threads friendly).
 */
public class JdkHttpUpstreamClientAdapter implements UpstreamEvaluationClientPort {

    public static final String CORRELATION_HEADER = "X-Correlation-Id";
    private final HttpClient httpClient;

    public JdkHttpUpstreamClientAdapter() {
        this.httpClient = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(Duration.ofSeconds(2))
                .build();
    }

    @Override
    public GatewayForwardResponse forward(GatewayRouteTarget target, GatewayForwardRequest request) {
        String base = target.baseUri().toString();
        String trimmedBase = base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
        URI evaluateUri = URI.create(trimmedBase + "/api/v1/evaluate");

        HttpRequest httpRequest = HttpRequest.newBuilder(evaluateUri)
                .timeout(Duration.ofMillis(request.timeoutMs()))
                .header("Content-Type", request.contentType())
                .header("Accept", "application/json")
                .header(CORRELATION_HEADER, request.correlationId())
                .POST(HttpRequest.BodyPublishers.ofByteArray(request.body()))
                .build();

        try {
            HttpResponse<byte[]> response = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofByteArray());
            String contentType = response.headers().firstValue("Content-Type").orElse("application/json");
            String echoedCorrelation = response.headers().firstValue(CORRELATION_HEADER).orElse(request.correlationId());
            return new GatewayForwardResponse(
                    response.statusCode(),
                    response.body(),
                    contentType,
                    target.routeKey(),
                    echoedCorrelation
            );
        } catch (HttpTimeoutException ex) {
            throw new GatewayExceptions.GatewayTimeoutException("Timeout ao encaminhar avaliação para " + target.routeKey(), ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new GatewayExceptions.UpstreamBadGatewayException("Requisição interrompida ao encaminhar para " + target.routeKey(), ex);
        } catch (IOException ex) {
            throw new GatewayExceptions.UpstreamBadGatewayException("Falha de comunicação com " + target.routeKey(), ex);
        }
    }
}
