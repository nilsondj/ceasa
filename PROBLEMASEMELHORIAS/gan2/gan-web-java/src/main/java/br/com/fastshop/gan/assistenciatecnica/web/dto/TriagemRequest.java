package br.com.fastshop.gan.assistenciatecnica.web.dto;

import jakarta.validation.constraints.NotBlank;

public record TriagemRequest(
        int classificacao,
        boolean dentroRegra,
        @NotBlank String motivo,
        boolean usuarioComPermissaoAlterarTriagem
) {
}
