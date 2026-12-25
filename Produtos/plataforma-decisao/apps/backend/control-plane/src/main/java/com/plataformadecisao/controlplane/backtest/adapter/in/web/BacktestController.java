package com.plataformadecisao.controlplane.backtest.adapter.in.web;

import com.plataformadecisao.controlplane.backtest.application.service.BacktestJobService;
import com.plataformadecisao.controlplane.backtest.application.service.BacktestJobService.BacktestPage;
import com.plataformadecisao.controlplane.backtest.application.service.BacktestJobService.DivergencePage;
import com.plataformadecisao.controlplane.backtest.application.service.BacktestJobService.SubmitBacktestCommand;
import com.plataformadecisao.controlplane.backtest.domain.model.BacktestDivergenceRecord;
import com.plataformadecisao.controlplane.backtest.domain.model.BacktestJob;
import com.plataformadecisao.controlplane.backtest.domain.model.BacktestJob.BacktestSourceType;
import com.plataformadecisao.controlplane.backtest.domain.model.BacktestJob.BacktestStatus;
import com.plataformadecisao.controlplane.engine.adapter.in.web.dto.PagedResponse;
import com.plataformadecisao.controlplane.governance.domain.port.out.CurrentActorPort;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
import java.io.InputStream;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.json.JsonMapper;

@RestController
@Tag(name = "Backtesting (What-If)", description = "Simulação em lote e matriz de impacto para motores NATIVE e APACHE_KIE_DMN")
public class BacktestController {

    private final BacktestJobService service;
    private final CurrentActorPort currentActorPort;
    private final JsonMapper jsonMapper;

    public BacktestController(BacktestJobService service, CurrentActorPort currentActorPort, JsonMapper jsonMapper) {
        this.service = service;
        this.currentActorPort = currentActorPort;
        this.jsonMapper = jsonMapper;
    }

    @PostMapping(value = "/api/v1/engines/{engineKey}/backtests", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<BacktestJob> submitNative(
        @PathVariable String engineKey,
        @RequestPart("metadata") String metadataJson,
        @RequestPart(value = "file", required = false) MultipartFile file,
        @RequestHeader(value = "X-Actor-Id", required = false) String actorHeader
    ) throws IOException {
        return submit("NATIVE", engineKey, metadataJson, file, actorHeader);
    }

    @PostMapping(value = "/api/v1/kie-engines/{engineKey}/backtests", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<BacktestJob> submitKie(
        @PathVariable String engineKey,
        @RequestPart("metadata") String metadataJson,
        @RequestPart(value = "file", required = false) MultipartFile file,
        @RequestHeader(value = "X-Actor-Id", required = false) String actorHeader
    ) throws IOException {
        return submit("APACHE_KIE_DMN", engineKey, metadataJson, file, actorHeader);
    }

    @GetMapping("/api/v1/engines/{engineKey}/backtests")
    public PagedResponse<BacktestJob> listNative(
        @PathVariable String engineKey,
        @RequestParam(required = false) BacktestStatus status,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        BacktestPage res = service.list("NATIVE", engineKey, status, page, size);
        return new PagedResponse<>(res.items(), res.page(), res.size(), res.totalElements(), res.totalPages());
    }

    @GetMapping("/api/v1/kie-engines/{engineKey}/backtests")
    public PagedResponse<BacktestJob> listKie(
        @PathVariable String engineKey,
        @RequestParam(required = false) BacktestStatus status,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        BacktestPage res = service.list("APACHE_KIE_DMN", engineKey, status, page, size);
        return new PagedResponse<>(res.items(), res.page(), res.size(), res.totalElements(), res.totalPages());
    }

    @GetMapping("/api/v1/engines/{engineKey}/backtests/{jobId}")
    public BacktestJob detailNative(@PathVariable String engineKey, @PathVariable String jobId) {
        return service.getDetail("NATIVE", engineKey, jobId);
    }

    @GetMapping("/api/v1/kie-engines/{engineKey}/backtests/{jobId}")
    public BacktestJob detailKie(@PathVariable String engineKey, @PathVariable String jobId) {
        return service.getDetail("APACHE_KIE_DMN", engineKey, jobId);
    }

    @PostMapping("/api/v1/engines/{engineKey}/backtests/{jobId}/cancel")
    public BacktestJob cancelNative(@PathVariable String engineKey, @PathVariable String jobId) {
        return service.cancel("NATIVE", engineKey, jobId);
    }

    @PostMapping("/api/v1/kie-engines/{engineKey}/backtests/{jobId}/cancel")
    public BacktestJob cancelKie(@PathVariable String engineKey, @PathVariable String jobId) {
        return service.cancel("APACHE_KIE_DMN", engineKey, jobId);
    }

    @GetMapping("/api/v1/engines/{engineKey}/backtests/{jobId}/divergences")
    public PagedResponse<BacktestDivergenceRecord> divergencesNative(
        @PathVariable String engineKey,
        @PathVariable String jobId,
        @RequestParam(required = false) String fromValue,
        @RequestParam(required = false) String toValue,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        DivergencePage res = service.listDivergences("NATIVE", engineKey, jobId, fromValue, toValue, page, size);
        return new PagedResponse<>(res.items(), res.page(), res.size(), res.totalElements(), res.totalPages());
    }

    @GetMapping("/api/v1/kie-engines/{engineKey}/backtests/{jobId}/divergences")
    public PagedResponse<BacktestDivergenceRecord> divergencesKie(
        @PathVariable String engineKey,
        @PathVariable String jobId,
        @RequestParam(required = false) String fromValue,
        @RequestParam(required = false) String toValue,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        DivergencePage res = service.listDivergences("APACHE_KIE_DMN", engineKey, jobId, fromValue, toValue, page, size);
        return new PagedResponse<>(res.items(), res.page(), res.size(), res.totalElements(), res.totalPages());
    }

    @GetMapping("/api/v1/engines/{engineKey}/backtests/{jobId}/report")
    public ResponseEntity<String> reportNative(
        @PathVariable String engineKey, @PathVariable String jobId, @RequestParam(defaultValue = "json") String format
    ) {
        return buildReportResponse("NATIVE", engineKey, jobId, format);
    }

    @GetMapping("/api/v1/kie-engines/{engineKey}/backtests/{jobId}/report")
    public ResponseEntity<String> reportKie(
        @PathVariable String engineKey, @PathVariable String jobId, @RequestParam(defaultValue = "json") String format
    ) {
        return buildReportResponse("APACHE_KIE_DMN", engineKey, jobId, format);
    }

    private ResponseEntity<BacktestJob> submit(
        String engineType, String engineKey, String metadataJson, MultipartFile file, String actorHeader
    ) throws IOException {
        SubmitBacktestMetadata meta = jsonMapper.readValue(metadataJson, SubmitBacktestMetadata.class);
        String actorId = currentActorPort.resolveCurrentActor(actorHeader).actorId();
        SubmitBacktestCommand cmd = new SubmitBacktestCommand(
            engineType, engineKey, meta.name(), meta.baselineVersion(), meta.candidateTarget(),
            meta.candidateVersion(), meta.primaryOutputField(), meta.sourceType(), meta.sampleLimit()
        );
        try (InputStream is = file != null ? file.getInputStream() : null) {
            BacktestJob created = service.submit(cmd, is, actorId);
            return ResponseEntity.status(HttpStatus.ACCEPTED).body(created);
        }
    }

    private ResponseEntity<String> buildReportResponse(String engineType, String engineKey, String jobId, String format) {
        String body = service.exportReport(engineType, engineKey, jobId, format);
        boolean isCsv = "csv".equalsIgnoreCase(format);
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"backtest-" + jobId + (isCsv ? ".csv\"" : ".json\""))
            .contentType(isCsv ? MediaType.parseMediaType("text/csv;charset=UTF-8") : MediaType.APPLICATION_JSON)
            .body(body);
    }

    public record SubmitBacktestMetadata(
        String name,
        int baselineVersion,
        String candidateTarget,
        Integer candidateVersion,
        String primaryOutputField,
        BacktestSourceType sourceType,
        Integer sampleLimit
    ) {}
}
