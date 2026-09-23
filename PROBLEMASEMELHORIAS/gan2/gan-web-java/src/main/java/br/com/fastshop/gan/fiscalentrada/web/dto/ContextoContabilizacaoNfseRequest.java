package br.com.fastshop.gan.fiscalentrada.web.dto;

import jakarta.validation.constraints.NotBlank;

public record ContextoContabilizacaoNfseRequest(
        boolean flagContabilizado,
        long numeroNfse,
        long numeroNfseCancelamento,
        @NotBlank String statusAtual,
        boolean cartaoPosa
) {
}
