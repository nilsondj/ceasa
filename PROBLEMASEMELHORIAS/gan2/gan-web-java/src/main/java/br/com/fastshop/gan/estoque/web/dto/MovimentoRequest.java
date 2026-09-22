package br.com.fastshop.gan.estoque.web.dto;

import br.com.fastshop.gan.estoque.domain.TipoMovimento;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

public record MovimentoRequest(
        @NotNull Integer empresaCodigo,
        @NotBlank String empresaFilial,
        @NotBlank String produtoFabricante,
        @NotBlank String produtoCodigo,
        @NotNull TipoMovimento tipo,
        @NotNull @Positive BigDecimal quantidade,
        BigDecimal custoUnitario,
        String documentoReferencia
) {
}
