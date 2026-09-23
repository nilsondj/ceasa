package br.com.fastshop.gan.financeiro.domain;

import java.math.BigDecimal;

/**
 * Resultado de uma baixa manual de caixa — ver {@code BaixaTituloService}.
 *
 * @param baixaTotal    {@code true} quando o valor aplicado quita o saldo em aberto por completo
 * @param troco         diferença devolvida ao caixa quando o valor aplicado excede o saldo em
 *                       aberto numa baixa total ({@link java.math.BigDecimal#ZERO} numa parcial)
 * @param saldoAnterior saldo em aberto antes da baixa ({@code nVlAux} no legado)
 */
public record ResultadoBaixaManual(boolean baixaTotal, BigDecimal troco, BigDecimal saldoAnterior) {
}
