package br.com.fastshop.gan.catalogo.web.dto;

import jakarta.validation.constraints.NotBlank;

public record CodigoBarrasRequest(
        @NotBlank String produtoFabricante,
        @NotBlank String produtoCodigo,
        @NotBlank String codigoEan
) {
}
