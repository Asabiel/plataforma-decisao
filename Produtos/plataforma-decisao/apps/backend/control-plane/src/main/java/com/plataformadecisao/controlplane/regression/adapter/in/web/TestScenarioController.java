package com.plataformadecisao.controlplane.regression.adapter.in.web;

import com.plataformadecisao.controlplane.engine.adapter.in.web.dto.PagedResponse;
import com.plataformadecisao.controlplane.governance.domain.port.out.CurrentActorPort;
import com.plataformadecisao.controlplane.regression.application.service.TestScenarioManagementService;
import com.plataformadecisao.controlplane.regression.application.service.TestSuiteExecutionService;
import com.plataformadecisao.controlplane.regression.domain.model.TestScenario;
import com.plataformadecisao.controlplane.regression.domain.model.TestSuiteRun;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Endpoints REST da suíte de testes de regressão para motores NATIVE e APACHE_KIE_DMN (US-020, RN-021).
 */
@RestController
@Tag(name = "Regression Tests", description = "CRUD, import/export (.json/.csv/.scesim) e execução de cenários de regressão")
public class TestScenarioController {

    private final TestScenarioManagementService managementService;
    private final TestSuiteExecutionService executionService;
    private final ScenarioImportExportService importExportService;
    private final CurrentActorPort currentActorPort;

    public TestScenarioController(
        TestScenarioManagementService managementService,
        TestSuiteExecutionService executionService,
        ScenarioImportExportService importExportService,
        CurrentActorPort currentActorPort
    ) {
        this.managementService = managementService;
        this.executionService = executionService;
        this.importExportService = importExportService;
        this.currentActorPort = currentActorPort;
    }

    public record SaveScenarioRequest(
        @NotBlank String name,
        String description,
        @NotNull Map<String, Object> input,
        @NotNull Map<String, Object> expectedOutput,
        Boolean expectedMatched,
        Boolean enabled,
        Long version
    ) {
    }

    public record RunSuiteRequest(String target, Integer versionNumber) {
    }

    @GetMapping("/api/v1/engines/{engineKey}/scenarios")
    public ResponseEntity<PagedResponse<TestScenario>> listNative(
        @PathVariable String engineKey,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size,
        @RequestParam(required = false) Boolean enabled
    ) {
        return list(TestScenarioManagementService.ENGINE_TYPE_NATIVE, engineKey, enabled, page, size);
    }

    @GetMapping("/api/v1/kie-engines/{engineKey}/scenarios")
    public ResponseEntity<PagedResponse<TestScenario>> listKie(
        @PathVariable String engineKey,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size,
        @RequestParam(required = false) Boolean enabled
    ) {
        return list(TestScenarioManagementService.ENGINE_TYPE_KIE, engineKey, enabled, page, size);
    }

    @PostMapping("/api/v1/engines/{engineKey}/scenarios")
    public ResponseEntity<TestScenario> createNative(
        @PathVariable String engineKey,
        @Valid @RequestBody SaveScenarioRequest req,
        @RequestHeader(name = "X-Actor-Id", required = false) String actorHeader
    ) {
        return create(TestScenarioManagementService.ENGINE_TYPE_NATIVE, "engines", engineKey, req, actorHeader);
    }

    @PostMapping("/api/v1/kie-engines/{engineKey}/scenarios")
    public ResponseEntity<TestScenario> createKie(
        @PathVariable String engineKey,
        @Valid @RequestBody SaveScenarioRequest req,
        @RequestHeader(name = "X-Actor-Id", required = false) String actorHeader
    ) {
        return create(TestScenarioManagementService.ENGINE_TYPE_KIE, "kie-engines", engineKey, req, actorHeader);
    }

    @PutMapping("/api/v1/engines/{engineKey}/scenarios/{scenarioId}")
    public ResponseEntity<TestScenario> updateNative(
        @PathVariable String engineKey,
        @PathVariable String scenarioId,
        @Valid @RequestBody SaveScenarioRequest req
    ) {
        return ResponseEntity.ok(managementService.update(
            TestScenarioManagementService.ENGINE_TYPE_NATIVE, engineKey, scenarioId,
            req.name(), req.description(), req.input(), req.expectedOutput(),
            req.expectedMatched(), req.enabled() == null || req.enabled(), req.version()
        ));
    }

    @PutMapping("/api/v1/kie-engines/{engineKey}/scenarios/{scenarioId}")
    public ResponseEntity<TestScenario> updateKie(
        @PathVariable String engineKey,
        @PathVariable String scenarioId,
        @Valid @RequestBody SaveScenarioRequest req
    ) {
        return ResponseEntity.ok(managementService.update(
            TestScenarioManagementService.ENGINE_TYPE_KIE, engineKey, scenarioId,
            req.name(), req.description(), req.input(), req.expectedOutput(),
            req.expectedMatched(), req.enabled() == null || req.enabled(), req.version()
        ));
    }

    @DeleteMapping("/api/v1/engines/{engineKey}/scenarios/{scenarioId}")
    public ResponseEntity<Void> deleteNative(@PathVariable String engineKey, @PathVariable String scenarioId) {
        managementService.delete(TestScenarioManagementService.ENGINE_TYPE_NATIVE, engineKey, scenarioId);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/api/v1/kie-engines/{engineKey}/scenarios/{scenarioId}")
    public ResponseEntity<Void> deleteKie(@PathVariable String engineKey, @PathVariable String scenarioId) {
        managementService.delete(TestScenarioManagementService.ENGINE_TYPE_KIE, engineKey, scenarioId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping(value = "/api/v1/engines/{engineKey}/scenarios/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ScenarioImportExportService.ImportResult> importNative(
        @PathVariable String engineKey,
        @RequestParam("file") MultipartFile file,
        @RequestHeader(name = "X-Actor-Id", required = false) String actorHeader
    ) throws IOException {
        return ResponseEntity.ok(importExportService.importFile(
            TestScenarioManagementService.ENGINE_TYPE_NATIVE, engineKey,
            file.getOriginalFilename(), file.getBytes(), resolveActor(actorHeader)
        ));
    }

    @PostMapping(value = "/api/v1/kie-engines/{engineKey}/scenarios/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ScenarioImportExportService.ImportResult> importKie(
        @PathVariable String engineKey,
        @RequestParam("file") MultipartFile file,
        @RequestHeader(name = "X-Actor-Id", required = false) String actorHeader
    ) throws IOException {
        return ResponseEntity.ok(importExportService.importFile(
            TestScenarioManagementService.ENGINE_TYPE_KIE, engineKey,
            file.getOriginalFilename(), file.getBytes(), resolveActor(actorHeader)
        ));
    }

    @GetMapping("/api/v1/engines/{engineKey}/scenarios/export")
    public ResponseEntity<String> exportNative(
        @PathVariable String engineKey,
        @RequestParam(defaultValue = "json") String format
    ) {
        return export(TestScenarioManagementService.ENGINE_TYPE_NATIVE, engineKey, format);
    }

    @GetMapping("/api/v1/kie-engines/{engineKey}/scenarios/export")
    public ResponseEntity<String> exportKie(
        @PathVariable String engineKey,
        @RequestParam(defaultValue = "json") String format
    ) {
        return export(TestScenarioManagementService.ENGINE_TYPE_KIE, engineKey, format);
    }

    @PostMapping("/api/v1/engines/{engineKey}/scenarios/run")
    @Operation(summary = "Executa todos os cenários habilitados contra DRAFT ou PUBLISHED")
    public ResponseEntity<TestSuiteRun> runNative(
        @PathVariable String engineKey,
        @RequestBody(required = false) RunSuiteRequest req,
        @RequestHeader(name = "X-Actor-Id", required = false) String actorHeader
    ) {
        String target = req == null ? "DRAFT" : req.target();
        Integer version = req == null ? null : req.versionNumber();
        return ResponseEntity.ok(executionService.runNative(engineKey, target, version, resolveActor(actorHeader)));
    }

    @PostMapping("/api/v1/kie-engines/{engineKey}/scenarios/run")
    @Operation(summary = "Executa todos os cenários habilitados DMN contra DRAFT ou PUBLISHED")
    public ResponseEntity<TestSuiteRun> runKie(
        @PathVariable String engineKey,
        @RequestBody(required = false) RunSuiteRequest req,
        @RequestHeader(name = "X-Actor-Id", required = false) String actorHeader
    ) {
        String target = req == null ? "DRAFT" : req.target();
        Integer version = req == null ? null : req.versionNumber();
        return ResponseEntity.ok(executionService.runKie(engineKey, target, version, resolveActor(actorHeader)));
    }

    @GetMapping("/api/v1/engines/{engineKey}/scenarios/runs")
    public ResponseEntity<PagedResponse<TestSuiteRun>> listRunsNative(
        @PathVariable String engineKey,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        return listRuns(TestScenarioManagementService.ENGINE_TYPE_NATIVE, engineKey, page, size);
    }

    @GetMapping("/api/v1/kie-engines/{engineKey}/scenarios/runs")
    public ResponseEntity<PagedResponse<TestSuiteRun>> listRunsKie(
        @PathVariable String engineKey,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        return listRuns(TestScenarioManagementService.ENGINE_TYPE_KIE, engineKey, page, size);
    }

    private ResponseEntity<PagedResponse<TestScenario>> list(
        String engineType, String engineKey, Boolean enabled, int page, int size
    ) {
        List<TestScenario> items = managementService.listPage(engineType, engineKey, enabled, page, size);
        long total = managementService.count(engineType, engineKey, enabled);
        int totalPages = (int) Math.ceil((double) total / size);
        return ResponseEntity.ok(new PagedResponse<>(items, page, size, total, totalPages));
    }

    private ResponseEntity<TestScenario> create(
        String engineType, String base, String engineKey, SaveScenarioRequest req, String actorHeader
    ) {
        TestScenario created = managementService.create(
            engineType, engineKey, req.name(), req.description(),
            req.input(), req.expectedOutput(), req.expectedMatched(),
            req.enabled() == null || req.enabled(), "MANUAL", resolveActor(actorHeader)
        );
        return ResponseEntity.created(URI.create("/api/v1/" + base + "/" + engineKey + "/scenarios/" + created.id()))
            .body(created);
    }

    private ResponseEntity<String> export(String engineType, String engineKey, String format) {
        List<TestScenario> all = managementService.listAllForExport(engineType, engineKey);
        if ("csv".equalsIgnoreCase(format)) {
            return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + engineKey + "-scenarios.csv\"")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(importExportService.exportCsv(all));
        }
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + engineKey + "-scenarios.json\"")
            .contentType(MediaType.APPLICATION_JSON)
            .body(importExportService.exportJson(all));
    }

    private ResponseEntity<PagedResponse<TestSuiteRun>> listRuns(String engineType, String engineKey, int page, int size) {
        List<TestSuiteRun> items = executionService.listRuns(engineType, engineKey, page, size);
        long total = executionService.countRuns(engineType, engineKey);
        int totalPages = (int) Math.ceil((double) total / size);
        return ResponseEntity.ok(new PagedResponse<>(items, page, size, total, totalPages));
    }

    private String resolveActor(String actorHeader) {
        return currentActorPort.resolveCurrentActor(actorHeader).actorId();
    }
}
