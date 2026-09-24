package br.com.fastshop.gan.parametros.celular.web.dto;

import jakarta.validation.constraints.NotBlank;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * {@code tabelaVendaExiste}/{@code produtoExiste}/{@code condicaoPagamentoExiste} são resolvidos
 * por quem chama — {@code FCADTAB}/{@code MAT}/{@code TCPG_VEN} não são modelados neste módulo.
 */
public record LinhaImportacaoPrecoRequest(@NotBlank String tabelaVenda, @NotBlank String codigoProduto,
                                           @NotBlank String operadora, @NotBlank String codigoPlano,
                                           BigDecimal preco, LocalDate dataInicio, LocalDate dataFim,
                                           BigDecimal valorRebate, String ativo, String condicaoPagamento,
                                           String modalidade, boolean tabelaVendaExiste, boolean produtoExiste,
                                           boolean condicaoPagamentoExiste) {
}
