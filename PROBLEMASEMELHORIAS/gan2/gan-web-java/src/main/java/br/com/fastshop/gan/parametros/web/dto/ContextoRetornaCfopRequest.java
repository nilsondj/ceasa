package br.com.fastshop.gan.parametros.web.dto;

import jakarta.validation.constraints.NotBlank;

public record ContextoRetornaCfopRequest(
        @NotBlank String tipoMovimento,
        boolean movimentoDeEntrada,
        String ufOrigem,
        String ufDestino,
        boolean comSubstituicaoTributaria,
        boolean fba,
        String cfopOrigem
) {
}
