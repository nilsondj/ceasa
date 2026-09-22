package br.com.fastshop.gan.trocas.web.dto;

import jakarta.validation.constraints.NotBlank;

public record OrdemColetaRequest(
        @NotBlank String cliente,
        @NotBlank String enderecoColeta,
        String transportadora,
        boolean frotaPropria
) {
}
