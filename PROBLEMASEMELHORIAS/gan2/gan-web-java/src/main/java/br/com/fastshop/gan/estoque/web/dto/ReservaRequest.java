package br.com.fastshop.gan.estoque.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

public record ReservaRequest(
        @NotNull Integer empresaCodigo,
        @NotBlank String empresaFilial,
        @NotBlank String produtoFabricante,
        @NotBlank String produtoCodigo,
        @NotNull @Positive BigDecimal quantidade,
        String referenciaPedido
) {
}
