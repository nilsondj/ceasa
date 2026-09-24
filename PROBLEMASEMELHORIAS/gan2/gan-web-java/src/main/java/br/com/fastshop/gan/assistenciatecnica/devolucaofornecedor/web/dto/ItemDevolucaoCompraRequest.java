package br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record ItemDevolucaoCompraRequest(@NotBlank String codigoProduto, @NotNull BigDecimal quantidade,
                                          BigDecimal custoReposicaoSimples, BigDecimal custoReposicaoJuridico,
                                          BigDecimal custoReposicaoAvp, BigDecimal rateioFrete, BigDecimal bonus,
                                          String codigoSituacaoTributaria) {
}
