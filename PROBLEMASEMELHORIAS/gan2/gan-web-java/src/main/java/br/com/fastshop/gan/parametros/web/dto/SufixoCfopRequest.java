package br.com.fastshop.gan.parametros.web.dto;

import jakarta.validation.constraints.NotBlank;

public record SufixoCfopRequest(
        @NotBlank String tipoMovimento,
        boolean comSubstituicaoTributaria,
        @NotBlank String sufixo
) {
}
