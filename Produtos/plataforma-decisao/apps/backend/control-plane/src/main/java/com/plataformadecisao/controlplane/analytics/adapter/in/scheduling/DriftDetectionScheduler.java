package com.plataformadecisao.controlplane.analytics.adapter.in.scheduling;

import com.plataformadecisao.controlplane.analytics.application.service.DriftDetectionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.analytics.drift.scheduler-enabled", havingValue = "true", matchIfMissing = true)
public class DriftDetectionScheduler {

    private static final Logger log = LoggerFactory.getLogger(DriftDetectionScheduler.class);
    private final DriftDetectionService driftDetectionService;

    public DriftDetectionScheduler(DriftDetectionService driftDetectionService) {
        this.driftDetectionService = driftDetectionService;
    }

    @Scheduled(fixedDelayString = "${app.analytics.drift.fixed-delay-ms:300000}")
    public void run() {
        int created = driftDetectionService.evaluateAllEnabled().size();
        if (created > 0) {
            log.info("DriftDetectionScheduler abriu {} novo(s) alerta(s) de drift", created);
        }
    }
}
