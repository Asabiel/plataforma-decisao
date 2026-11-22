package com.plataformadecisao.controlplane.kiedmn.adapter.in.web;

import com.plataformadecisao.controlplane.engine.adapter.in.web.dto.PagedResponse;
import com.plataformadecisao.controlplane.kiedmn.adapter.in.web.dto.CreateKieEngineRequest;
import com.plataformadecisao.controlplane.kiedmn.adapter.in.web.dto.KieEngineResponse;
import com.plataformadecisao.controlplane.kiedmn.adapter.in.web.dto.KieEngineSummaryResponse;
import com.plataformadecisao.controlplane.kiedmn.adapter.in.web.dto.UpdateKieEngineRequest;
import com.plataformadecisao.controlplane.kiedmn.domain.exception.InvalidKieEngineMetadataException;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieEngine;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieEngineSortField;
import com.plataformadecisao.controlplane.kiedmn.domain.model.KieSortDirection;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.CreateKieEngineUseCase;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.GetKieEngineUseCase;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.ListKieEnginesUseCase;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.ListKieEnginesUseCase.ListKieEnginesQuery;
import com.plataformadecisao.controlplane.kiedmn.domain.port.in.UpdateKieEngineUseCase;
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
 * Adapter REST de entrada segregado para gerenciamento de motores Apache KIE DMN (US-009).
 */
@RestController
@RequestMapping("/api/v1/kie-engines")
@Tag(name = "KIE DMN Engines", description = "Cadastro, listagem, consulta e atualização de motores Apache KIE DMN")
public class KieEngineController {

    private static final String BASE_PATH = "/api/v1/kie-engines/";

    private final CreateKieEngineUseCase createUseCase;
    private final ListKieEnginesUseCase listUseCase;
    private final GetKieEngineUseCase getUseCase;
    private final UpdateKieEngineUseCase updateUseCase;
    private final KieEngineWebMapper mapper;

    public KieEngineController(
        CreateKieEngineUseCase createUseCase,
        ListKieEnginesUseCase listUseCase,
        GetKieEngineUseCase getUseCase,
        UpdateKieEngineUseCase updateUseCase,
        KieEngineWebMapper mapper
    ) {
        this.createUseCase = createUseCase;
        this.listUseCase = listUseCase;
        this.getUseCase = getUseCase;
        this.updateUseCase = updateUseCase;
        this.mapper = mapper;
    }

    @PostMapping
    @Operation(summary = "Cadastra um novo motor Apache KIE DMN segregado do catálogo nativo")
    public ResponseEntity<KieEngineResponse> create(@Valid @RequestBody CreateKieEngineRequest request) {
        KieEngine created = createUseCase.create(mapper.toCreateCommand(request));
        URI location = URI.create(BASE_PATH + created.engineKey().value());
        return ResponseEntity.created(location).body(mapper.toResponse(created));
    }

    @GetMapping
    @Operation(summary = "Lista motores Apache KIE DMN de forma paginada, ordenada e filtrada")
    public ResponseEntity<PagedResponse<KieEngineSummaryResponse>> list(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size,
        @RequestParam(defaultValue = "createdAt,desc") String sort,
        @RequestParam(required = false) String search
    ) {
        SortSpec sortSpec = parseSort(sort);
        ListKieEnginesQuery query = new ListKieEnginesQuery(page, size, sortSpec.field(), sortSpec.direction(), search);
        return ResponseEntity.ok(mapper.toSummaryPage(listUseCase.list(query)));
    }

    @GetMapping("/{engineKey}")
    @Operation(summary = "Consulta detalhes de um motor Apache KIE DMN pelo engineKey")
    public ResponseEntity<KieEngineResponse> getByKey(@PathVariable String engineKey) {
        KieEngine engine = getUseCase.getByKey(new EngineKey(engineKey));
        return ResponseEntity.ok(mapper.toResponse(engine));
    }

    @PutMapping("/{engineKey}")
    @Operation(summary = "Atualiza metadados DMN de um motor Apache KIE existente (controle otimista via version)")
    public ResponseEntity<KieEngineResponse> update(
        @PathVariable String engineKey,
        @Valid @RequestBody UpdateKieEngineRequest request
    ) {
        KieEngine updated = updateUseCase.update(mapper.toUpdateCommand(engineKey, request));
        return ResponseEntity.ok(mapper.toResponse(updated));
    }

    static SortSpec parseSort(String rawSort) {
        if (rawSort == null || rawSort.isBlank()) {
            return new SortSpec(KieEngineSortField.CREATED_AT, KieSortDirection.DESC);
        }
        String[] parts = rawSort.split(",", -1);
        if (parts.length > 2) {
            throw new InvalidKieEngineMetadataException("sort", "Parâmetro sort inválido. Use '<campo>,<asc|desc>'.");
        }
        KieEngineSortField field = switch (parts[0].trim()) {
            case "createdAt" -> KieEngineSortField.CREATED_AT;
            case "name" -> KieEngineSortField.NAME;
            case "engineKey" -> KieEngineSortField.ENGINE_KEY;
            default -> throw new InvalidKieEngineMetadataException(
                "sort",
                "Campo de ordenação inválido. Valores permitidos: createdAt, name, engineKey."
            );
        };
        if (parts.length == 1) {
            return new SortSpec(field, KieSortDirection.DESC);
        }
        KieSortDirection direction = switch (parts[1].trim().toLowerCase(Locale.ROOT)) {
            case "asc" -> KieSortDirection.ASC;
            case "desc" -> KieSortDirection.DESC;
            default -> throw new InvalidKieEngineMetadataException(
                "sort",
                "Direção de ordenação inválida. Valores permitidos: asc, desc."
            );
        };
        return new SortSpec(field, direction);
    }

    record SortSpec(KieEngineSortField field, KieSortDirection direction) {
    }
}
