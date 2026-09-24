package br.com.fastshop.gan.parametros.domain;

import java.math.BigDecimal;

/**
 * Um item do pedido para fins de cálculo de frete — equivalente aos campos de
 * {@code FCARP_CP} lidos por {@code CalcFret()}. Ver
 * docs-claude/business-rules/08c-frete-agendamento-entrega.md, seção 1.2.
 *
 * <p><b>Deliberadamente fora desta versão</b>: agregação de itens de "conjunto" (kit) e rateio
 * proporcional para pedidos de revenda — ver README.
 *
 * @param isento {@code true} para itens marcados BRINDE/BONIF, excluídos do cálculo
 */
public record ItemFrete(BigDecimal quantidade, BigDecimal valorUnitario, boolean linhaBranca, boolean isento) {
}
