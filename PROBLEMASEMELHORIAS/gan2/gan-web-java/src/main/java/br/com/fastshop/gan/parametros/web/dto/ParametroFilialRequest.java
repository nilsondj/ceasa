package br.com.fastshop.gan.parametros.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record ParametroFilialRequest(
        @NotNull Integer empresa,
        @NotBlank String filial,
        @NotBlank String pserie,
        @NotBlank String pserienfe
) {
}
