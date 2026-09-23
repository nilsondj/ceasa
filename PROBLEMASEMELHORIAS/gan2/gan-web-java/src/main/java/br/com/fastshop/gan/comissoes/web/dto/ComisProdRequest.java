package br.com.fastshop.gan.comissoes.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;

public record ComisProdRequest(
        @NotBlank String codigoProduto,
        @NotNull BigDecimal valor,
        @NotNull LocalDate dataVenda,
        String tabela,
        boolean conjunto,
        BigDecimal baseCalculoConjunto,
        boolean vendedorM1,
        BigDecimal percentualM1,
        boolean vendedorComissaoMista,
        BigDecimal percentualComissaoMista
) {
}
