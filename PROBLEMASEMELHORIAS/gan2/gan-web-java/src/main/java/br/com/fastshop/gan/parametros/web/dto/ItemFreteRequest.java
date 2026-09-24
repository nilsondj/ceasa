package br.com.fastshop.gan.parametros.web.dto;

import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record ItemFreteRequest(@NotNull BigDecimal quantidade, @NotNull BigDecimal valorUnitario,
                                boolean linhaBranca, boolean isento) {
}
