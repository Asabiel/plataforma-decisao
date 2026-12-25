package com.plataformadecisao.gateway;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class DecisionGatewayIT {

    private static HttpServer stubRuntime;
    private static int stubPort;

    @LocalServerPort
    private int port;

    @BeforeAll
    static void startStub() throws IOException {
        stubRuntime = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        stubPort = stubRuntime.getAddress().getPort();
        stubRuntime.createContext("/api/v1/evaluate", exchange -> {
            String corr = exchange.getRequestHeaders().getFirst("X-Correlation-Id");
            byte[] response = ("{\"matched\":true,\"correlation\":\"" + corr + "\"}").getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            if (corr != null) {
                exchange.getResponseHeaders().add("X-Correlation-Id", corr);
            }
            exchange.sendResponseHeaders(200, response.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(response);
            }
        });
        stubRuntime.start();
    }

    @AfterAll
    static void stopStub() {
        if (stubRuntime != null) {
            stubRuntime.stop(0);
        }
    }

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) {
        registry.add("app.gateway.static-routes.[NATIVE:motor-credito]", () -> "http://127.0.0.1:" + stubPort);
    }

    @Test
    void proxiesEvaluateAndListsRoutesEndToEnd() throws Exception {
        HttpClient client = HttpClient.newHttpClient();

        HttpResponse<String> routesResp = client.send(
                HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/v1/gateway/routes")).GET().build(),
                HttpResponse.BodyHandlers.ofString()
        );
        assertThat(routesResp.statusCode()).isEqualTo(200);
        assertThat(routesResp.body()).contains("motor-credito");

        HttpResponse<String> evalResp = client.send(
                HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/v1/gateway/evaluate/NATIVE/motor-credito"))
                        .header("Content-Type", "application/json")
                        .header("X-Correlation-Id", "it-corr-99")
                        .POST(HttpRequest.BodyPublishers.ofString("{\"input\":{\"score\":800}}"))
                        .build(),
                HttpResponse.BodyHandlers.ofString()
        );
        assertThat(evalResp.statusCode()).isEqualTo(200);
        assertThat(evalResp.headers().firstValue("X-Gateway-Target-Engine")).contains("NATIVE:motor-credito");
        assertThat(evalResp.headers().firstValue("X-Correlation-Id")).contains("it-corr-99");
        assertThat(evalResp.body()).contains("\"matched\":true").contains("it-corr-99");
    }
}
