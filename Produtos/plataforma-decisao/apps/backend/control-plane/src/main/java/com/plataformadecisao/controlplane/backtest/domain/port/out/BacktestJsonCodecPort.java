package com.plataformadecisao.controlplane.backtest.domain.port.out;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * Porta de parsing/serialização JSON para manter {@code backtest.application} livre de imports Jackson (pureza hexagonal).
 */
public interface BacktestJsonCodecPort {
    long countJsonArrayItems(Path file);
    List<Map<String, Object>> readJsonArray(Path file);
    String writeJson(Object value);
}
