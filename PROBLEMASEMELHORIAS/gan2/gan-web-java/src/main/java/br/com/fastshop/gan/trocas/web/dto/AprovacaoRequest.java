package br.com.fastshop.gan.trocas.web.dto;

import jakarta.validation.constraints.NotBlank;

public record AprovacaoRequest(
        @NotBlank String grupoUsuario,
        long diasDesdeAberturaDaNf,
        boolean condicaoPagamentoRestrita
) {
}
