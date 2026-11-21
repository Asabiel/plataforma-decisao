package com.plataformadecisao.runtime;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Aplicação template isolada do Execution Plane configurável por {@code ENGINE_KEY} (US-005).
 */
@SpringBootApplication
public class EngineRuntimeApplication {

    public static void main(String[] args) {
        SpringApplication.run(EngineRuntimeApplication.class, args);
    }
}
