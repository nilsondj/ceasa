package br.com.fastshop.gan.trocas.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

public record ItemTrocaRequest(
        @NotBlank String codigoProduto,
        BigDecimal valorUnitario,
        @NotNull @Positive BigDecimal quantidade,
        @NotNull @Positive BigDecimal quantidadeOriginalNf
) {
}
