package com.plataformadecisao.controlplane.engine;

import com.plataformadecisao.controlplane.engine.domain.model.DecisionEngine;
import com.plataformadecisao.core.engine.EngineContract;
import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.engine.FieldType;
import com.plataformadecisao.core.engine.InputFieldDefinition;
import com.plataformadecisao.core.engine.OutputFieldDefinition;
import java.time.Instant;
import java.util.List;

/**
 * Fábrica de objetos reais de domínio reutilizada pelos testes do Control Plane (sem mocks de Value Objects).
 */
public final class EngineFixtures {

    public static final String ENGINE_ID = "01934a8b-7f21-7000-8a11-3c9f01a2b3c4";
    public static final String ENGINE_KEY = "elegibilidade-credito";
    public static final Instant CREATED_AT = Instant.parse("2026-11-20T17:15:00Z");
    public static final Instant UPDATED_AT = Instant.parse("2026-11-20T18:30:00Z");

    private EngineFixtures() {
    }

    public static EngineContract minimalContract() {
        return new EngineContract(
            List.of(new InputFieldDefinition("idade", FieldType.NUMBER, true, "Idade do solicitante")),
            List.of(new OutputFieldDefinition("aprovado", FieldType.BOOLEAN, "Indica aprovação"))
        );
    }

    public static EngineContract fullContract() {
        return new EngineContract(
            List.of(
                new InputFieldDefinition("idade", FieldType.NUMBER, true, "Idade do solicitante"),
                new InputFieldDefinition("nome", FieldType.STRING, false, null),
                new InputFieldDefinition("possuiConta", FieldType.BOOLEAN, true, null),
                new InputFieldDefinition("tags", FieldType.LIST, false, null)
            ),
            List.of(
                new OutputFieldDefinition("aprovado", FieldType.BOOLEAN, "Indica aprovação"),
                new OutputFieldDefinition("motivo", FieldType.STRING, null)
            )
        );
    }

    public static DecisionEngine persistedEngine(Long version, Integer latestPublishedVersion) {
        return new DecisionEngine(
            ENGINE_ID,
            new EngineKey(ENGINE_KEY),
            "Elegibilidade de Crédito",
            "Avalia elegibilidade de crédito PF.",
            fullContract(),
            latestPublishedVersion,
            version,
            CREATED_AT,
            CREATED_AT
        );
    }
}
