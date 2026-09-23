package br.com.fastshop.gan.parametros.web.dto;

import jakarta.validation.constraints.NotBlank;

public record PrazoRemessaFilialRequest(
        @NotBlank String filial,
        int domingo,
        int segunda,
        int terca,
        int quarta,
        int quinta,
        int sexta,
        int sabado
) {
}
