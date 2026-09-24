package br.com.fastshop.gan.parametros.precotabela.web.dto;

import java.math.BigDecimal;

public record RecalcularPrecoRequest(BigDecimal custoReposicao, BigDecimal comissaoVendedor, BigDecimal aliquotaIcms,
                                      BigDecimal percentualPis, BigDecimal percentualCofins, BigDecimal percentualBljp,
                                      BigDecimal percentualBlja, BigDecimal percentualBadm, BigDecimal percentualGanho,
                                      BigDecimal percentualAdicional, BigDecimal taxaJurosPeriodo,
                                      BigDecimal taxaPromocional, int nProc, boolean tabelaDeLoja, boolean lote,
                                      String aprovadorLogado) {
}
