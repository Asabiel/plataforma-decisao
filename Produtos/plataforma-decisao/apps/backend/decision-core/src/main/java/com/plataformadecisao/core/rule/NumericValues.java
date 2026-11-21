package com.plataformadecisao.core.rule;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Objects;
import java.util.Optional;

/**
 * Utilitário puro para normalização numérica finita em {@link BigDecimal} e comparação escalar exata (RN-012).
 */
public final class NumericValues {

    private NumericValues() {
    }

    public static Optional<BigDecimal> toFiniteBigDecimal(Object rawValue) {
        if (rawValue instanceof BigDecimal bd) {
            return Optional.of(bd);
        }
        if (rawValue instanceof BigInteger bi) {
            return Optional.of(new BigDecimal(bi));
        }
        if (rawValue instanceof Integer
            || rawValue instanceof Long
            || rawValue instanceof Short
            || rawValue instanceof Byte) {
            return Optional.of(BigDecimal.valueOf(((Number) rawValue).longValue()));
        }
        if (rawValue instanceof Double d) {
            return (Double.isNaN(d) || Double.isInfinite(d))
                ? Optional.empty()
                : Optional.of(BigDecimal.valueOf(d));
        }
        if (rawValue instanceof Float f) {
            return (Float.isNaN(f) || Float.isInfinite(f))
                ? Optional.empty()
                : Optional.of(new BigDecimal(Float.toString(f)));
        }
        return Optional.empty();
    }

    public static boolean scalarEquals(Object left, Object right) {
        if (left == right) {
            return true;
        }
        if (left == null || right == null) {
            return false;
        }
        Optional<BigDecimal> leftBd = toFiniteBigDecimal(left);
        Optional<BigDecimal> rightBd = toFiniteBigDecimal(right);
        if (leftBd.isPresent() && rightBd.isPresent()) {
            return leftBd.get().compareTo(rightBd.get()) == 0;
        }
        return Objects.equals(left, right);
    }
}
