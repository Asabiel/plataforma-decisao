package com.plataformadecisao.controlplane.kiedmn;

import com.plataformadecisao.controlplane.kiedmn.domain.model.EngineType;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieEngine;
import com.plataformadecisao.core.engine.EngineKey;
import java.time.Instant;

public final class KieEngineFixtures {

    public static final Instant NOW = Instant.parse("2026-11-21T19:00:00Z");
    public static final EngineKey KIE_ENGINE_KEY = new EngineKey("credito-dmn");
    public static final String NAMESPACE = "https://plataforma-decisao.local/dmn/credito-dmn";
    public static final String MODEL_NAME = "CreditoPF";

    private KieEngineFixtures() {
    }

    public static KieEngine persistedKieEngine() {
        return persistedKieEngine("credito-dmn", 0L);
    }

    public static KieEngine persistedKieEngine(String key, long version) {
        return new KieEngine(
            "kie-id-" + key,
            new EngineKey(key),
            EngineType.APACHE_KIE_DMN,
            "Avaliação de Crédito DMN",
            "Motor DMN para score de crédito.",
            "https://plataforma-decisao.local/dmn/" + key,
            MODEL_NAME,
            null,
            version,
            NOW,
            NOW
        );
    }
}
