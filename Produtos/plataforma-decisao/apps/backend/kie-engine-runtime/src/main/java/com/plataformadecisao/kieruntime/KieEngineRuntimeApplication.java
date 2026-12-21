package com.plataformadecisao.kieruntime;

import com.plataformadecisao.kieruntime.evaluation.config.KieRuntimeProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/**
 * Ponto de entrada do microsserviço isolado de Execution Plane para modelos Apache KIE DMN (US-013, ADR-0003).
 */
@SpringBootApplication
@EnableConfigurationProperties(KieRuntimeProperties.class)
public class KieEngineRuntimeApplication {

    public static void main(String[] args) {
        SpringApplication.run(KieEngineRuntimeApplication.class, args);
    }
}
