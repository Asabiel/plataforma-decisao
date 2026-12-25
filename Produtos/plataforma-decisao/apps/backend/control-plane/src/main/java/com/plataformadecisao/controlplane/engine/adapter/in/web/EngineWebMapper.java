package com.plataformadecisao.controlplane.engine.adapter.in.web;

import com.plataformadecisao.controlplane.engine.adapter.in.web.dto.CreateEngineRequest;
import com.plataformadecisao.controlplane.engine.adapter.in.web.dto.EngineResponse;
import com.plataformadecisao.controlplane.engine.adapter.in.web.dto.EngineSummaryResponse;
import com.plataformadecisao.controlplane.engine.adapter.in.web.dto.InputFieldRequest;
import com.plataformadecisao.controlplane.engine.adapter.in.web.dto.InputFieldResponse;
import com.plataformadecisao.controlplane.engine.adapter.in.web.dto.OutputFieldRequest;
import com.plataformadecisao.controlplane.engine.adapter.in.web.dto.OutputFieldResponse;
import com.plataformadecisao.controlplane.engine.adapter.in.web.dto.PagedResponse;
import com.plataformadecisao.controlplane.engine.adapter.in.web.dto.UpdateEngineRequest;
import com.plataformadecisao.controlplane.engine.domain.model.DecisionEngine;
import com.plataformadecisao.controlplane.engine.domain.model.EnginePage;
import com.plataformadecisao.controlplane.engine.domain.port.in.CreateEngineUseCase.CreateEngineCommand;
import com.plataformadecisao.controlplane.engine.domain.port.in.UpdateEngineUseCase.UpdateEngineCommand;
import com.plataformadecisao.core.engine.EngineContract;
import com.plataformadecisao.core.engine.EngineKey;
import com.plataformadecisao.core.engine.InputFieldDefinition;
import com.plataformadecisao.core.engine.InvalidEngineContractException;
import com.plataformadecisao.core.engine.OutputFieldDefinition;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Mapeia contratos HTTP da borda web para modelos de decisão e respostas REST.
 */
@Component
public class EngineWebMapper {

    public CreateEngineCommand toCreateCommand(CreateEngineRequest payload) {
        return new CreateEngineCommand(
            new EngineKey(payload.engineKey()),
            payload.name(),
            payload.description(),
            convertContract(payload.inputFields(), payload.outputFields())
        );
    }

    public UpdateEngineCommand toUpdateCommand(String keyParam, UpdateEngineRequest payload) {
        return new UpdateEngineCommand(
            new EngineKey(keyParam),
            payload.name(),
            payload.description(),
            convertContract(payload.inputFields(), payload.outputFields()),
            payload.version(),
            payload.toPoliciesOrNull()
        );
    }

    public EngineResponse toEngineResponse(DecisionEngine engine) {
        return new EngineResponse(
            engine.id(),
            engine.engineKey().value(),
            engine.name(),
            engine.description(),
            toInputResponses(engine.contract()),
            toOutputResponses(engine.contract()),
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

    public static List<InputFieldResponse> toInputResponses(EngineContract contract) {
        return contract.inputFields().stream()
            .map(item -> new InputFieldResponse(item.name(), item.type(), item.required(), item.description(), item.pii()))
            .toList();
    }

    public static List<OutputFieldResponse> toOutputResponses(EngineContract contract) {
        return contract.outputFields().stream()
            .map(item -> new OutputFieldResponse(item.name(), item.type(), item.description(), item.pii()))
            .toList();
    }

    public PagedResponse<EngineSummaryResponse> toSummaryPage(EnginePage page) {
        List<EngineSummaryResponse> rows = page.items().stream()
            .map(EngineWebMapper::toSummaryRow)
            .toList();
        return new PagedResponse<>(rows, page.page(), page.size(), page.totalElements(), page.totalPages());
    }

    private static EngineSummaryResponse toSummaryRow(DecisionEngine engine) {
        return new EngineSummaryResponse(
            engine.id(),
            engine.engineKey().value(),
            engine.name(),
            engine.description(),
            engine.contract().inputFields().size(),
            engine.contract().outputFields().size(),
            engine.latestPublishedVersion(),
            engine.version(),
            engine.createdAt(),
            engine.updatedAt()
        );
    }

    private static EngineContract convertContract(
        List<InputFieldRequest> inputDtos,
        List<OutputFieldRequest> outputDtos
    ) {
        List<InputFieldDefinition> inputs = inputDtos == null
            ? List.of()
            : inputDtos.stream()
                .map(EngineWebMapper::toInputField)
                .toList();
        List<OutputFieldDefinition> outputs = outputDtos == null
            ? List.of()
            : outputDtos.stream()
                .map(EngineWebMapper::toOutputField)
                .toList();
        return new EngineContract(inputs, outputs);
    }

    private static InputFieldDefinition toInputField(InputFieldRequest dto) {
        if (dto == null) {
            throw InvalidEngineContractException.invalidField("inputFields", "Definição de campo não pode ser nula.");
        }
        return new InputFieldDefinition(dto.name(), dto.type(), dto.required(), dto.description(), Boolean.TRUE.equals(dto.pii()));
    }

    private static OutputFieldDefinition toOutputField(OutputFieldRequest dto) {
        if (dto == null) {
            throw InvalidEngineContractException.invalidField("outputFields", "Definição de campo não pode ser nula.");
        }
        return new OutputFieldDefinition(dto.name(), dto.type(), dto.description(), Boolean.TRUE.equals(dto.pii()));
    }
}
