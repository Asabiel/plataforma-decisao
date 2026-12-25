package com.plataformadecisao.controlplane.ai.adapter.out.llm;

import com.plataformadecisao.controlplane.ai.domain.exception.AiExceptions.AiProviderDisabledException;
import com.plataformadecisao.controlplane.ai.domain.model.AiModels.LlmCompletion;
import com.plataformadecisao.controlplane.ai.domain.port.out.AiPorts.LlmProviderPort;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.ai.enabled", havingValue = "false", matchIfMissing = true)
public class NoOpLlmProviderAdapter implements LlmProviderPort {

    @Override
    public LlmCompletion complete(String systemPrompt, String sanitizedUserPrompt) {
        throw new AiProviderDisabledException("Assistente de autoria por IA desabilitado neste ambiente (app.ai.enabled=false).");
    }
}
