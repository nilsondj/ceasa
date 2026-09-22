package br.com.fastshop.gan.estoque.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ProdutoRequest(
        @NotBlank @Size(min = 2, max = 2) String fabricante,
        @NotBlank @Size(min = 1, max = 12) String codigo,
        @NotBlank @Size(max = 53) String descricao
) {
}
