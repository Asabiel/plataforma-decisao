package com.plataformadecisao.controlplane.analytics.adapter.in.web;

import com.plataformadecisao.controlplane.analytics.application.service.AnalyticsQueryService;
import com.plataformadecisao.controlplane.analytics.domain.model.AnalyticsSummary;
import com.plataformadecisao.controlplane.analytics.domain.model.DeadRuleInfo;
import com.plataformadecisao.controlplane.analytics.domain.model.DriftAlert;
import com.plataformadecisao.controlplane.analytics.domain.model.DriftAlertStatus;
import com.plataformadecisao.controlplane.analytics.domain.model.RuleHitRate;
import com.plataformadecisao.controlplane.engine.adapter.in.web.dto.PagedResponse;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class AnalyticsController {

    private final AnalyticsQueryService queryService;

    public AnalyticsController(AnalyticsQueryService queryService) {
        this.queryService = queryService;
    }

    public record AcknowledgeDriftRequest(String note) {}

    @GetMapping("/api/v1/engines/{engineKey}/analytics/summary")
    public AnalyticsSummary getNativeSummary(
            @PathVariable String engineKey,
            @RequestParam(defaultValue = "24h") String window,
            @RequestParam(required = false) Integer ruleVersion
    ) {
        return queryService.getSummary("NATIVE", engineKey, window, ruleVersion);
    }

    @GetMapping("/api/v1/kie-engines/{engineKey}/analytics/summary")
    public AnalyticsSummary getKieSummary(
            @PathVariable String engineKey,
            @RequestParam(defaultValue = "24h") String window,
            @RequestParam(required = false) Integer ruleVersion
    ) {
        return queryService.getSummary("APACHE_KIE_DMN", engineKey, window, ruleVersion);
    }

    @GetMapping("/api/v1/engines/{engineKey}/analytics/rule-hit-rate")
    public List<RuleHitRate> getNativeRuleHitRate(
            @PathVariable String engineKey,
            @RequestParam(defaultValue = "24h") String window,
            @RequestParam(required = false) Integer ruleVersion
    ) {
        return queryService.getRuleHitRates("NATIVE", engineKey, window, ruleVersion);
    }

    @GetMapping("/api/v1/kie-engines/{engineKey}/analytics/rule-hit-rate")
    public List<RuleHitRate> getKieRuleHitRate(
            @PathVariable String engineKey,
            @RequestParam(defaultValue = "24h") String window,
            @RequestParam(required = false) Integer ruleVersion
    ) {
        return queryService.getRuleHitRates("APACHE_KIE_DMN", engineKey, window, ruleVersion);
    }

    @GetMapping("/api/v1/engines/{engineKey}/analytics/dead-rules")
    public List<DeadRuleInfo> getNativeDeadRules(
            @PathVariable String engineKey,
            @RequestParam(required = false) Integer days
    ) {
        return queryService.getDeadRules("NATIVE", engineKey, days);
    }

    @GetMapping("/api/v1/kie-engines/{engineKey}/analytics/dead-rules")
    public List<DeadRuleInfo> getKieDeadRules(
            @PathVariable String engineKey,
            @RequestParam(required = false) Integer days
    ) {
        return queryService.getDeadRules("APACHE_KIE_DMN", engineKey, days);
    }

    @GetMapping("/api/v1/engines/{engineKey}/analytics/drift-alerts")
    public PagedResponse<DriftAlert> getNativeDriftAlerts(
            @PathVariable String engineKey,
            @RequestParam(required = false) DriftAlertStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return paged("NATIVE", engineKey, status, page, size);
    }

    @GetMapping("/api/v1/kie-engines/{engineKey}/analytics/drift-alerts")
    public PagedResponse<DriftAlert> getKieDriftAlerts(
            @PathVariable String engineKey,
            @RequestParam(required = false) DriftAlertStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return paged("APACHE_KIE_DMN", engineKey, status, page, size);
    }

    @PostMapping("/api/v1/engines/{engineKey}/analytics/drift-alerts/{alertId}/acknowledge")
    public DriftAlert acknowledgeNative(
            @PathVariable String engineKey,
            @PathVariable String alertId,
            @RequestBody(required = false) AcknowledgeDriftRequest body,
            Authentication auth
    ) {
        return queryService.acknowledgeAlert("NATIVE", engineKey, alertId, actor(auth), body == null ? null : body.note());
    }

    @PostMapping("/api/v1/kie-engines/{engineKey}/analytics/drift-alerts/{alertId}/acknowledge")
    public DriftAlert acknowledgeKie(
            @PathVariable String engineKey,
            @PathVariable String alertId,
            @RequestBody(required = false) AcknowledgeDriftRequest body,
            Authentication auth
    ) {
        return queryService.acknowledgeAlert("APACHE_KIE_DMN", engineKey, alertId, actor(auth), body == null ? null : body.note());
    }

    private PagedResponse<DriftAlert> paged(String engineType, String engineKey, DriftAlertStatus status, int page, int size) {
        List<DriftAlert> items = queryService.listDriftAlerts(engineType, engineKey, status, page, size);
        long total = queryService.countDriftAlerts(engineType, engineKey, status);
        int totalPages = size <= 0 ? 0 : (int) Math.ceil((double) total / size);
        return new PagedResponse<>(items, page, size, total, totalPages);
    }

    private static String actor(Authentication auth) {
        return auth == null ? "local-user" : auth.getName();
    }
}
