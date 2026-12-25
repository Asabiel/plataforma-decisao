package com.plataformadecisao.controlplane.analytics.domain.port;

import com.plataformadecisao.controlplane.analytics.domain.model.DriftAlert;
import com.plataformadecisao.controlplane.analytics.domain.model.DriftAlertStatus;

import java.util.List;
import java.util.Optional;

public interface DriftAlertRepositoryPort {

    DriftAlert save(DriftAlert alert);

    Optional<DriftAlert> findByIdAndEngine(String alertId, String engineType, String engineKey);

    boolean existsOpenAlert(String engineType, String engineKey, String metricName, String fieldValue);

    List<DriftAlert> findByEngine(String engineType, String engineKey, DriftAlertStatus status, int page, int size);

    long countByEngine(String engineType, String engineKey, DriftAlertStatus status);

    long countAllOpen(String engineType, String engineKey);
}
