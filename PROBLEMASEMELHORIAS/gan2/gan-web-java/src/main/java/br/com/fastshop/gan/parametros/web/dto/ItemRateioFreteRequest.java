package br.com.fastshop.gan.parametros.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record ItemRateioFreteRequest(@NotBlank String chaveNotaFiscal, @NotNull BigDecimal cubagem) {
}
