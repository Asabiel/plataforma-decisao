package com.plataformadecisao.controlplane.kiedmn.adapter.in.web;

import com.plataformadecisao.controlplane.engine.adapter.in.web.dto.PagedResponse;
import com.plataformadecisao.controlplane.kiedmn.adapter.in.web.dto.CreateKieEngineRequest;
import com.plataformadecisao.controlplane.kiedmn.adapter.in.web.dto.KieEngineResponse;
import com.plataformadecisao.controlplane.kiedmn.adapter.in.web.dto.KieEngineSummaryResponse;
import com.plataformadecisao.controlplane.kiedmn.adapter.in.web.dto.UpdateKieEngineRequest;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieEngine;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieEnginePage;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.CreateKieEngineUseCase.CreateKieEngineCommand;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.UpdateKieEngineUseCase.UpdateKieEngineCommand;
import com.plataformadecisao.core.engine.EngineKey;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Mapeia contratos HTTP da borda web para modelos de motores Apache KIE DMN e respostas REST.
 */
@Component
public class KieEngineWebMapper {

    public CreateKieEngineCommand toCreateCommand(CreateKieEngineRequest payload) {
        return new CreateKieEngineCommand(
            new EngineKey(payload.engineKey()),
            payload.name(),
            payload.description(),
            payload.modelNamespace(),
            payload.modelName()
        );
    }

    public UpdateKieEngineCommand toUpdateCommand(String keyParam, UpdateKieEngineRequest payload) {
        return new UpdateKieEngineCommand(
            new EngineKey(keyParam),
            payload.name(),
            payload.description(),
            payload.modelNamespace(),
            payload.modelName(),
            payload.version(),
            payload.toPoliciesOrNull()
        );
    }

    public KieEngineResponse toResponse(KieEngine engine) {
        return new KieEngineResponse(
            engine.id(),
            engine.engineKey().value(),
            engine.engineType().name(),
            engine.name(),
            engine.description(),
            engine.modelNamespace(),
            engine.modelName(),
            engine.latestPublishedVersion(),
            engine.version(),
            engine.createdAt(),
            engine.updatedAt(),
            engine.policies().staticAnalysisPolicy(),
            engine.policies().regressionGatePolicy(),
            engine.policies().governancePolicy(),
            engine.policies().auditPolicy(),
            engine.policies().driftPolicy()
        );
    }

    public PagedResponse<KieEngineSummaryResponse> toSummaryPage(KieEnginePage page) {
        List<KieEngineSummaryResponse> rows = page.items().stream()
            .map(KieEngineWebMapper::toSummaryRow)
            .toList();
        return new PagedResponse<>(rows, page.page(), page.size(), page.totalElements(), page.totalPages());
    }

    private static KieEngineSummaryResponse toSummaryRow(KieEngine engine) {
        return new KieEngineSummaryResponse(
            engine.id(),
            engine.engineKey().value(),
            engine.engineType().name(),
            engine.name(),
            engine.description(),
            engine.modelNamespace(),
            engine.modelName(),
            engine.latestPublishedVersion(),
            engine.version(),
            engine.createdAt(),
            engine.updatedAt()
        );
    }
}
