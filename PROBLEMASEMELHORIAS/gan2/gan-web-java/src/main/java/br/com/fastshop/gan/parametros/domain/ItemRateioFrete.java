package br.com.fastshop.gan.parametros.domain;

import java.math.BigDecimal;

/**
 * Uma nota fiscal vinculada a um conhecimento de transporte (CT-e) de uma fatura, com sua
 * cubagem — insumo de {@code RateioFreteService}. Ver
 * docs-claude/business-rules/08c-frete-agendamento-entrega.md, seção 2.5.
 *
 * <p>{@code roadshow_calc()} (cálculo de cubagem) não é portado nesta versão — o valor já
 * calculado é fornecido por quem chama.
 */
public record ItemRateioFrete(String chaveNotaFiscal, BigDecimal cubagem) {
}
