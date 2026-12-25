package com.plataformadecisao.gateway.routing.adapter.in.web;

import com.plataformadecisao.gateway.routing.domain.exception.GatewayExceptions;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;

@RestControllerAdvice
public class GatewayExceptionHandler {

    @ExceptionHandler(GatewayExceptions.InvalidRequestException.class)
    ProblemDetail handleInvalidRequest(GatewayExceptions.InvalidRequestException ex) {
        return build(HttpStatus.BAD_REQUEST, ex.getCode(), "Requisição inválida", ex.getMessage());
    }

    @ExceptionHandler(GatewayExceptions.PayloadTooLargeException.class)
    ProblemDetail handlePayloadTooLarge(GatewayExceptions.PayloadTooLargeException ex) {
        return build(HttpStatus.CONTENT_TOO_LARGE, ex.getCode(), "Payload acima do limite permitido", ex.getMessage());
    }

    @ExceptionHandler(GatewayExceptions.RouteNotFoundException.class)
    ProblemDetail handleRouteNotFound(GatewayExceptions.RouteNotFoundException ex) {
        return build(HttpStatus.NOT_FOUND, ex.getCode(), "Rota não encontrada", ex.getMessage());
    }

    @ExceptionHandler(GatewayExceptions.RateLimitedException.class)
    ProblemDetail handleRateLimited(GatewayExceptions.RateLimitedException ex) {
        return build(HttpStatus.TOO_MANY_REQUESTS, ex.getCode(), "Limite de taxa excedido", ex.getMessage());
    }

    @ExceptionHandler(GatewayExceptions.CircuitOpenException.class)
    ProblemDetail handleCircuitOpen(GatewayExceptions.CircuitOpenException ex) {
        return build(HttpStatus.SERVICE_UNAVAILABLE, ex.getCode(), "Circuito aberto", ex.getMessage());
    }

    @ExceptionHandler(GatewayExceptions.GatewayTimeoutException.class)
    ProblemDetail handleTimeout(GatewayExceptions.GatewayTimeoutException ex) {
        return build(HttpStatus.GATEWAY_TIMEOUT, ex.getCode(), "Tempo limite excedido no runtime", ex.getMessage());
    }

    @ExceptionHandler(GatewayExceptions.UpstreamBadGatewayException.class)
    ProblemDetail handleBadGateway(GatewayExceptions.UpstreamBadGatewayException ex) {
        return build(HttpStatus.BAD_GATEWAY, ex.getCode(), "Falha ao contatar runtime de destino", ex.getMessage());
    }

    private ProblemDetail build(HttpStatus status, String code, String title, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(URI.create("https://plataforma-decisao.local/errors/" + code));
        problem.setTitle(title);
        problem.setProperty("code", code);
        return problem;
    }
}
