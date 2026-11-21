package com.plataformadecisao.core.rule;

import java.math.BigDecimal;
import java.math.BigInteger;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class NumericValuesTest {

    @Test
    void deveConverterTiposNumericosFinitosParaBigDecimalERejeitarNaoFinitos() {
        assertThat(NumericValues.toFiniteBigDecimal(new BigDecimal("12.34"))).contains(new BigDecimal("12.34"));
        assertThat(NumericValues.toFiniteBigDecimal(BigInteger.valueOf(99))).contains(new BigDecimal("99"));
        assertThat(NumericValues.toFiniteBigDecimal(42)).contains(BigDecimal.valueOf(42));
        assertThat(NumericValues.toFiniteBigDecimal(42L)).contains(BigDecimal.valueOf(42));
        assertThat(NumericValues.toFiniteBigDecimal((short) 7)).contains(BigDecimal.valueOf(7));
        assertThat(NumericValues.toFiniteBigDecimal((byte) 3)).contains(BigDecimal.valueOf(3));
        assertThat(NumericValues.toFiniteBigDecimal(15.25d))
            .hasValueSatisfying(bd -> assertThat(bd).isEqualByComparingTo("15.25"));
        assertThat(NumericValues.toFiniteBigDecimal(2.5f))
            .hasValueSatisfying(bd -> assertThat(bd).isEqualByComparingTo("2.5"));

        assertThat(NumericValues.toFiniteBigDecimal(Double.NaN)).isEmpty();
        assertThat(NumericValues.toFiniteBigDecimal(Double.POSITIVE_INFINITY)).isEmpty();
        assertThat(NumericValues.toFiniteBigDecimal(Float.NaN)).isEmpty();
        assertThat(NumericValues.toFiniteBigDecimal(Float.NEGATIVE_INFINITY)).isEmpty();
        assertThat(NumericValues.toFiniteBigDecimal("123")).isEmpty();
        assertThat(NumericValues.toFiniteBigDecimal(null)).isEmpty();
    }

    @Test
    void deveCompararEscalaresUsandoBigDecimalCompareToParaNumeros() {
        assertThat(NumericValues.scalarEquals(new BigDecimal("100"), new BigDecimal("100.00"))).isTrue();
        assertThat(NumericValues.scalarEquals(100, new BigDecimal("100.00"))).isTrue();
        assertThat(NumericValues.scalarEquals(100, 101)).isFalse();
        assertThat(NumericValues.scalarEquals("abc", "abc")).isTrue();
        assertThat(NumericValues.scalarEquals("abc", "def")).isFalse();
        assertThat(NumericValues.scalarEquals(null, null)).isTrue();
        assertThat(NumericValues.scalarEquals("abc", null)).isFalse();
        assertThat(NumericValues.scalarEquals(null, "abc")).isFalse();
    }
}
