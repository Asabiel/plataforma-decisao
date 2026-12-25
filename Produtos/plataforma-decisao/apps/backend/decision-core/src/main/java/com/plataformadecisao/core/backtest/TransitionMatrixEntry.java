package com.plataformadecisao.core.backtest;

import java.util.Objects;

/**
 * Célula da matriz de transição {@code De -> Para} do backtesting em lote (RN-024).
 */
public record TransitionMatrixEntry(String fromValue, String toValue, long count) {

    public TransitionMatrixEntry {
        fromValue = Objects.requireNonNullElse(fromValue, "NULL");
        toValue = Objects.requireNonNullElse(toValue, "NULL");
        if (count < 0) {
            throw new IllegalArgumentException("count não pode ser negativo.");
        }
    }
}
