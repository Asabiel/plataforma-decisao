package com.plataformadecisao.controlplane.kiedmn.adapter.in.web;

import com.plataformadecisao.controlplane.kiedmn.adapter.in.web.dto.KieDmnDraftResponse;
import com.plataformadecisao.controlplane.kiedmn.adapter.in.web.dto.KieDmnModelSummaryResponse;
import com.plataformadecisao.controlplane.kiedmn.adapter.in.web.dto.SaveKieDmnDraftRequest;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnDraft;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.SaveKieDmnDraftUseCase.SaveKieDmnDraftCommand;
import com.plataformadecisao.core.engine.EngineKey;
import org.springframework.stereotype.Component;

/**
 * Mapeia contratos HTTP da borda web para casos de uso e respostas de rascunho DMN.
 */
@Component
public class KieDmnDraftWebMapper {

    static final String DEFAULT_ACTOR = "portal-analyst";

    public SaveKieDmnDraftCommand toCommand(String rawEngineKey, SaveKieDmnDraftRequest request, String actorId) {
        String effectiveActor = (actorId == null || actorId.isBlank()) ? DEFAULT_ACTOR : actorId.trim();
        return new SaveKieDmnDraftCommand(
            new EngineKey(rawEngineKey),
            request.dmnXml(),
            request.version(),
            effectiveActor
        );
    }

    public KieDmnDraftResponse toResponse(KieDmnDraft draft) {
        KieDmnModelSummaryResponse summary = new KieDmnModelSummaryResponse(
            draft.modelSummary().modelNamespace(),
            draft.modelSummary().modelName(),
            draft.modelSummary().decisionNames(),
            draft.modelSummary().inputDataNames()
        );
        return new KieDmnDraftResponse(
            draft.id(),
            draft.engineKey().value(),
            draft.dmnXml(),
            summary,
            draft.xmlSizeBytes(),
            draft.basedOnVersion(),
            draft.version(),
            draft.updatedBy(),
            draft.createdAt(),
            draft.updatedAt()
        );
    }
}
