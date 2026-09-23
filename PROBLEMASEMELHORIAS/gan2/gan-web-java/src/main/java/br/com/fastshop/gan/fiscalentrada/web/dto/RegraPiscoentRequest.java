package br.com.fastshop.gan.fiscalentrada.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record RegraPiscoentRequest(
        @NotBlank String cfop,
        @NotBlank String linha,
        @NotBlank String produto,
        @NotBlank String tipoMovimento,
        boolean suframa,
        @NotBlank String cstPis,
        @NotNull BigDecimal aliquotaPis,
        @NotBlank String cstCofins,
        @NotNull BigDecimal aliquotaCofins
) {
}
