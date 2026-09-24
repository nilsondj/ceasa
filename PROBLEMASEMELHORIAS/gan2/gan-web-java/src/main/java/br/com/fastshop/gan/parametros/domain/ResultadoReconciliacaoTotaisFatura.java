package br.com.fastshop.gan.parametros.domain;

import java.math.BigDecimal;

/**
 * Resultado de {@code ReconciliacaoTotaisFaturaService#reconciliar} — os totais oficiais da
 * fatura são sempre o maior valor entre o gravado no cabeçalho e o recalculado a partir dos
 * conhecimentos já lançados (proteção contra dessincronização).
 */
public record ResultadoReconciliacaoTotaisFatura(int quantidadeConhecimentos, BigDecimal valorFatura) {
}
