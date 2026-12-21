package com.plataformadecisao.kieruntime.evaluation.adapter.in.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.List;
import org.slf4j.MDC;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.json.JsonMapper;

/**
 * Garante o limite máximo de 65.536 bytes (64 KB) no corpo de {@code POST /api/v1/evaluate},
 * cobrindo tanto {@code Content-Length} explícito quanto {@code Transfer-Encoding: chunked}.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class PayloadSizeLimitFilter extends OncePerRequestFilter {

    public static final int MAX_PAYLOAD_BYTES = 65_536;
    private static final String EVALUATE_PATH = "/api/v1/evaluate";

    private final Clock clock;
    private final JsonMapper jsonMapper;

    public PayloadSizeLimitFilter(ObjectProvider<Clock> clockProvider, ObjectProvider<JsonMapper> jsonMapperProvider) {
        this.clock = clockProvider.getIfAvailable(Clock::systemUTC);
        this.jsonMapper = jsonMapperProvider.getIfAvailable(() -> JsonMapper.builder().build());
    }

    @Override
    protected void doFilterInternal(
        HttpServletRequest request,
        HttpServletResponse response,
        FilterChain filterChain
    ) throws ServletException, IOException {
        if (!HttpMethod.POST.matches(request.getMethod()) || !EVALUATE_PATH.equals(request.getRequestURI())) {
            filterChain.doFilter(request, response);
            return;
        }

        if (request.getContentLengthLong() > MAX_PAYLOAD_BYTES) {
            writeTooLargeProblem(request, response);
            return;
        }

        byte[] body = readBoundedBody(request.getInputStream());
        if (body == null) {
            writeTooLargeProblem(request, response);
            return;
        }

        filterChain.doFilter(new CachedBodyRequestWrapper(request, body), response);
    }

    private byte[] readBoundedBody(InputStream inputStream) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] chunk = new byte[4096];
        int totalRead = 0;
        int bytesRead;
        while ((bytesRead = inputStream.read(chunk)) != -1) {
            totalRead += bytesRead;
            if (totalRead > MAX_PAYLOAD_BYTES) {
                return null;
            }
            buffer.write(chunk, 0, bytesRead);
        }
        return buffer.toByteArray();
    }

    private void writeTooLargeProblem(HttpServletRequest request, HttpServletResponse response) throws IOException {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
            HttpStatus.BAD_REQUEST,
            "Payload excede o limite máximo permitido de %d bytes (64 KB).".formatted(MAX_PAYLOAD_BYTES)
        );
        problem.setType(URI.create(KieRuntimeGlobalExceptionHandler.ERROR_TYPE_BASE + "validation-error"));
        problem.setTitle("Requisição inválida");
        problem.setInstance(URI.create(request.getRequestURI()));
        problem.setProperty("code", "VALIDATION_ERROR");
        String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);
        problem.setProperty("correlationId", correlationId != null ? correlationId : request.getHeader(CorrelationIdFilter.HEADER_NAME));
        problem.setProperty("timestamp", clock.instant());
        problem.setProperty("errors", List.of());

        response.setStatus(HttpStatus.BAD_REQUEST.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(jsonMapper.writeValueAsString(problem));
    }

    private static final class CachedBodyRequestWrapper extends HttpServletRequestWrapper {

        private final byte[] body;

        CachedBodyRequestWrapper(HttpServletRequest request, byte[] body) {
            super(request);
            this.body = body;
        }

        @Override
        public int getContentLength() {
            return body.length;
        }

        @Override
        public long getContentLengthLong() {
            return body.length;
        }

        @Override
        public ServletInputStream getInputStream() {
            ByteArrayInputStream input = new ByteArrayInputStream(body);
            return new ServletInputStream() {
                @Override
                public boolean isFinished() {
                    return input.available() == 0;
                }

                @Override
                public boolean isReady() {
                    return true;
                }

                @Override
                public void setReadListener(ReadListener readListener) {
                    // Leitura síncrona sobre buffer já carregado
                }

                @Override
                public int read() {
                    return input.read();
                }
            };
        }
    }
}
