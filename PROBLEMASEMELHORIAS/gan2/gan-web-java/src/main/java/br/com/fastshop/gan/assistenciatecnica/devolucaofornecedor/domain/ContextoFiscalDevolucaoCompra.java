package br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.domain;

import java.math.BigDecimal;

/**
 * Valores fiscais de um pedido de devolução de compra, já calculados pelo chamador — ver
 * {@link PedidoDevolucaoCompra} sobre a decisão de não modelar o motor de cálculo fiscal de
 * {@code emiss_nfcompl()} nesta reescrita.
 */
public record ContextoFiscalDevolucaoCompra(BigDecimal valorIcms, BigDecimal valorIcmsSt, BigDecimal valorIpi,
                                             BigDecimal valorPis, BigDecimal valorCofins, BigDecimal valorFrete,
                                             BigDecimal valorEncargoCompra) {
}
