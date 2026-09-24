package br.com.fastshop.gan.fiscalentrada.domain;

import java.math.BigDecimal;

/**
 * Um registro de {@code ETERCMOV} — movimento de estoque de terceiros (consignação). Ver
 * {@code SaldoTerceiroService}.
 */
public record MovimentoTerceiro(BigDecimal quantidade, BigDecimal valor, VesTerceiro ves) {
}
