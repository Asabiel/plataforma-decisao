package com.plataformadecisao.controlplane.ruleset.adapter.in.web;

import com.plataformadecisao.controlplane.ruleset.adapter.in.web.dto.RuleDraftResponse;
import com.plataformadecisao.controlplane.ruleset.adapter.in.web.dto.SaveRuleDraftRequest;
import com.plataformadecisao.controlplane.ruleset.domain.model.RuleDraft;
import com.plataformadecisao.controlplane.ruleset.domain.port.in.GetRuleDraftUseCase;
import com.plataformadecisao.controlplane.ruleset.domain.port.in.SaveRuleDraftUseCase;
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
 * Endpoints REST para gerenciamento de rascunhos (DRAFT) de Tabela de Decisão de motores.
 */
@RestController
@RequestMapping("/api/v1/engines/{engineKey}/draft")
@Tag(name = "Rule Drafts", description = "Gerenciamento de rascunhos (DRAFT) de Tabela de Decisão por motor")
public class RuleDraftController {

    static final String ACTOR_ID_HEADER = "X-Actor-Id";

    private final GetRuleDraftUseCase getRuleDraftUseCase;
    private final SaveRuleDraftUseCase saveRuleDraftUseCase;
    private final RuleDraftWebMapper webMapper;

    public RuleDraftController(
        GetRuleDraftUseCase getRuleDraftUseCase,
        SaveRuleDraftUseCase saveRuleDraftUseCase,
        RuleDraftWebMapper webMapper
    ) {
        this.getRuleDraftUseCase = getRuleDraftUseCase;
        this.saveRuleDraftUseCase = saveRuleDraftUseCase;
        this.webMapper = webMapper;
    }

    @GetMapping
    @Operation(summary = "Consulta o rascunho ativo de Tabela de Decisão do motor")
    public ResponseEntity<RuleDraftResponse> getDraft(@PathVariable String engineKey) {
        RuleDraft draft = getRuleDraftUseCase.getByEngineKey(engineKey);
        return ResponseEntity.ok(webMapper.toResponse(draft));
    }

    @PutMapping
    @Operation(summary = "Cria ou atualiza o rascunho de Tabela de Decisão do motor com controle otimista")
    public ResponseEntity<RuleDraftResponse> saveDraft(
        @PathVariable String engineKey,
        @Valid @RequestBody SaveRuleDraftRequest request,
        @RequestHeader(name = ACTOR_ID_HEADER, required = false) String actorId
    ) {
        RuleDraft saved = saveRuleDraftUseCase.save(webMapper.toCommand(engineKey, request, actorId));
        return ResponseEntity.ok(webMapper.toResponse(saved));
    }
}
