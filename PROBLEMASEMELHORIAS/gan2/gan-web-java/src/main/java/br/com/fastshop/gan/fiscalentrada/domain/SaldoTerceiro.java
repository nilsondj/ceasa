package br.com.fastshop.gan.fiscalentrada.domain;

import java.math.BigDecimal;

/**
 * Saldo de estoque de terceiros (consignação) — equivalente a um registro de {@code ETERC}. Ver
 * {@code SaldoTerceiroService}.
 */
public record SaldoTerceiro(BigDecimal quantidade, BigDecimal valor) {

    public static SaldoTerceiro zero() {
        return new SaldoTerceiro(BigDecimal.ZERO, BigDecimal.ZERO);
    }
}
