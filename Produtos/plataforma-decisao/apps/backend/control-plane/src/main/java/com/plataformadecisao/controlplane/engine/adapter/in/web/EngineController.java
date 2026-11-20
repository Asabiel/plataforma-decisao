package com.plataformadecisao.controlplane.engine.adapter.in.web;

import com.plataformadecisao.controlplane.engine.adapter.in.web.dto.CreateEngineRequest;
import com.plataformadecisao.controlplane.engine.adapter.in.web.dto.EngineResponse;
import com.plataformadecisao.controlplane.engine.adapter.in.web.dto.EngineSummaryResponse;
import com.plataformadecisao.controlplane.engine.adapter.in.web.dto.PagedResponse;
import com.plataformadecisao.controlplane.engine.adapter.in.web.dto.UpdateEngineRequest;
import com.plataformadecisao.controlplane.engine.domain.exception.InvalidEngineMetadataException;
import com.plataformadecisao.controlplane.engine.domain.model.DecisionEngine;
import com.plataformadecisao.controlplane.engine.domain.model.EngineSortField;
import com.plataformadecisao.controlplane.engine.domain.model.SortDirection;
import com.plataformadecisao.controlplane.engine.domain.port.in.CreateEngineUseCase;
import com.plataformadecisao.controlplane.engine.domain.port.in.GetEngineUseCase;
import com.plataformadecisao.controlplane.engine.domain.port.in.ListEnginesUseCase;
import com.plataformadecisao.controlplane.engine.domain.port.in.ListEnginesUseCase.ListEnginesQuery;
import com.plataformadecisao.controlplane.engine.domain.port.in.UpdateEngineUseCase;
import com.plataformadecisao.core.engine.EngineKey;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.Locale;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Adapter REST de entrada para o gerenciamento de motores de decisão (US-001).
 */
@RestController
@RequestMapping("/api/v1/engines")
@Tag(name = "Engines", description = "Cadastro, listagem, consulta e atualização de motores de decisão")
public class EngineController {

    private static final String BASE_PATH = "/api/v1/engines/";

    private final CreateEngineUseCase createEngineUseCase;
    private final ListEnginesUseCase listEnginesUseCase;
    private final GetEngineUseCase getEngineUseCase;
    private final UpdateEngineUseCase updateEngineUseCase;
    private final EngineWebMapper mapper;

    public EngineController(
        CreateEngineUseCase createEngineUseCase,
        ListEnginesUseCase listEnginesUseCase,
        GetEngineUseCase getEngineUseCase,
        UpdateEngineUseCase updateEngineUseCase,
        EngineWebMapper mapper
    ) {
        this.createEngineUseCase = createEngineUseCase;
        this.listEnginesUseCase = listEnginesUseCase;
        this.getEngineUseCase = getEngineUseCase;
        this.updateEngineUseCase = updateEngineUseCase;
        this.mapper = mapper;
    }

    @PostMapping
    @Operation(summary = "Cadastra um novo motor de decisão com seu contrato de entrada e saída")
    public ResponseEntity<EngineResponse> create(@Valid @RequestBody CreateEngineRequest request) {
        DecisionEngine created = createEngineUseCase.create(mapper.toCreateCommand(request));
        URI location = URI.create(BASE_PATH + created.engineKey().value());
        return ResponseEntity.created(location).body(mapper.toEngineResponse(created));
    }

    @GetMapping
    @Operation(summary = "Lista motores de decisão de forma paginada, com ordenação e busca opcional")
    public ResponseEntity<PagedResponse<EngineSummaryResponse>> list(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size,
        @RequestParam(defaultValue = "createdAt,desc") String sort,
        @RequestParam(required = false) String search
    ) {
        SortSpec sortSpec = parseSort(sort);
        ListEnginesQuery query = new ListEnginesQuery(page, size, sortSpec.field(), sortSpec.direction(), search);
        return ResponseEntity.ok(mapper.toSummaryPage(listEnginesUseCase.list(query)));
    }

    @GetMapping("/{engineKey}")
    @Operation(summary = "Consulta os detalhes de um motor de decisão pelo engineKey")
    public ResponseEntity<EngineResponse> getByKey(@PathVariable String engineKey) {
        DecisionEngine engine = getEngineUseCase.getByKey(new EngineKey(engineKey));
        return ResponseEntity.ok(mapper.toEngineResponse(engine));
    }

    @PutMapping("/{engineKey}")
    @Operation(summary = "Atualiza metadados e contrato de um motor existente (controle otimista via version)")
    public ResponseEntity<EngineResponse> update(
        @PathVariable String engineKey,
        @Valid @RequestBody UpdateEngineRequest request
    ) {
        DecisionEngine updated = updateEngineUseCase.update(mapper.toUpdateCommand(engineKey, request));
        return ResponseEntity.ok(mapper.toEngineResponse(updated));
    }

    static SortSpec parseSort(String rawSort) {
        if (rawSort == null || rawSort.isBlank()) {
            return new SortSpec(EngineSortField.CREATED_AT, SortDirection.DESC);
        }
        String[] parts = rawSort.split(",", -1);
        if (parts.length > 2) {
            throw new InvalidEngineMetadataException("sort", "Parâmetro sort inválido. Use '<campo>,<asc|desc>'.");
        }
        EngineSortField field = switch (parts[0].trim()) {
            case "createdAt" -> EngineSortField.CREATED_AT;
            case "name" -> EngineSortField.NAME;
            case "engineKey" -> EngineSortField.ENGINE_KEY;
            default -> throw new InvalidEngineMetadataException(
                "sort",
                "Campo de ordenação inválido. Valores permitidos: createdAt, name, engineKey."
            );
        };
        if (parts.length == 1) {
            return new SortSpec(field, SortDirection.DESC);
        }
        SortDirection direction = switch (parts[1].trim().toLowerCase(Locale.ROOT)) {
            case "asc" -> SortDirection.ASC;
            case "desc" -> SortDirection.DESC;
            default -> throw new InvalidEngineMetadataException(
                "sort",
                "Direção de ordenação inválida. Valores permitidos: asc, desc."
            );
        };
        return new SortSpec(field, direction);
    }

    record SortSpec(EngineSortField field, SortDirection direction) {
    }
}
