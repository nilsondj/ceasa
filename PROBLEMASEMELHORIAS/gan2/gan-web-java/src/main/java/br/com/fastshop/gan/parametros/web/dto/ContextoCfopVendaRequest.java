package br.com.fastshop.gan.parametros.web.dto;

import jakarta.validation.constraints.NotBlank;

public record ContextoCfopVendaRequest(
        @NotBlank String ufFilial,
        @NotBlank String ufCliente,
        String cidadeCliente,
        boolean contribuinte,
        @NotBlank String tipoMovimento,
        boolean comSubstituicaoTributaria,
        boolean temConvenioIcms,
        String filialVenda
) {
}
