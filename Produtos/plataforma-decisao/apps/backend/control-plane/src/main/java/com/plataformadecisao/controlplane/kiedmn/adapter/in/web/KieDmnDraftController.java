package com.plataformadecisao.controlplane.kiedmn.adapter.in.web;

import com.plataformadecisao.controlplane.kiedmn.adapter.in.web.dto.KieDmnDraftResponse;
import com.plataformadecisao.controlplane.kiedmn.adapter.in.web.dto.SaveKieDmnDraftRequest;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieDmnDraft;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.GetKieDmnDraftUseCase;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.SaveKieDmnDraftUseCase;
import com.plataformadecisao.core.engine.EngineKey;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoints REST segregados para consulta e salvamento seguro de rascunhos (.dmn) DMN (US-010, RN-014).
 */
@RestController
@RequestMapping("/api/v1/kie-engines/{engineKey}/draft")
@Tag(name = "KIE DMN Drafts", description = "Consulta e salvamento de rascunhos (.dmn) Apache KIE com proteção XXE e limite 512 KB")
public class KieDmnDraftController {

    static final String ACTOR_ID_HEADER = "X-Actor-Id";

    private final GetKieDmnDraftUseCase getUseCase;
    private final SaveKieDmnDraftUseCase saveUseCase;
    private final KieDmnDraftWebMapper mapper;

    public KieDmnDraftController(
        GetKieDmnDraftUseCase getUseCase,
        SaveKieDmnDraftUseCase saveUseCase,
        KieDmnDraftWebMapper mapper
    ) {
        this.getUseCase = getUseCase;
        this.saveUseCase = saveUseCase;
        this.mapper = mapper;
    }

    @GetMapping
    @Operation(summary = "Consulta o rascunho (.dmn) ativo de um motor Apache KIE DMN")
    public ResponseEntity<KieDmnDraftResponse> getDraft(@PathVariable String engineKey) {
        KieDmnDraft draft = getUseCase.getByEngineKey(new EngineKey(engineKey));
        return ResponseEntity.ok(mapper.toResponse(draft));
    }

    @PutMapping
    @Operation(summary = "Valida (anti-XXE, <= 512 KB, KIE DMN) e salva o rascunho (.dmn) com controle otimista")
    public ResponseEntity<KieDmnDraftResponse> saveDraft(
        @PathVariable String engineKey,
        @Valid @RequestBody SaveKieDmnDraftRequest request,
        @RequestHeader(name = ACTOR_ID_HEADER, required = false) String actorId
    ) {
        KieDmnDraft saved = saveUseCase.save(mapper.toCommand(engineKey, request, actorId));
        return ResponseEntity.ok(mapper.toResponse(saved));
    }
}
