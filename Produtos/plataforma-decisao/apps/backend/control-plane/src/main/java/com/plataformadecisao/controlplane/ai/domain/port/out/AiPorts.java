package com.plataformadecisao.controlplane.ai.domain.port.out;

import com.plataformadecisao.controlplane.ai.domain.model.AiModels.AiAuthoringAuditRecord;
import com.plataformadecisao.controlplane.ai.domain.model.AiModels.LlmCompletion;
import java.util.List;

public interface AiPorts {

    interface LlmProviderPort {
        LlmCompletion complete(String systemPrompt, String sanitizedUserPrompt);
    }

    interface AiAuditRepositoryPort {
        AiAuthoringAuditRecord save(AiAuthoringAuditRecord record);
        List<AiAuthoringAuditRecord> findByTenant(String tenantId, String engineKey, int page, int size);
    }
}
