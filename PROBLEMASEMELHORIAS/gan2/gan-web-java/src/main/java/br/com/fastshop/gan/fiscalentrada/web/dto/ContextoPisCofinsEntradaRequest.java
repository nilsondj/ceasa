package br.com.fastshop.gan.fiscalentrada.web.dto;

import jakarta.validation.constraints.NotBlank;

public record ContextoPisCofinsEntradaRequest(
        @NotBlank String cfop,
        @NotBlank String linhaProduto,
        @NotBlank String codigoProduto,
        @NotBlank String tipoMovimento,
        boolean suframa,
        boolean materiaPrimaOuBemComReducaoBaseNegativa,
        boolean notaOrigemBonificacao,
        boolean devolucaoEmFilialBlocoK
) {
}
