package br.com.fastshop.gan.trocas.web.dto;

import jakarta.validation.constraints.NotBlank;

public record NumeroSerieRequest(
        @NotBlank String codigoProduto,
        @NotBlank String numeroSerie
) {
}
