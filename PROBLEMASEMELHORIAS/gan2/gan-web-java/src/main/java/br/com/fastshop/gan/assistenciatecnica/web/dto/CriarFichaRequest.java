package br.com.fastshop.gan.assistenciatecnica.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record CriarFichaRequest(
        @NotNull Integer empresa,
        @NotBlank String filial,
        @NotBlank String codigoProduto,
        @NotBlank String numeroSerie,
        String flag,
        String motivo
) {
}
