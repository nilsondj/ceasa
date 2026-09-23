package br.com.fastshop.gan.fiscalentrada.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

public record ChaveControleStRequest(
        @NotBlank String cnpjFornecedor,
        @NotBlank String numeroNotaFiscal,
        @NotNull LocalDate dataEmissaoNota,
        @NotBlank String codigoProduto
) {
}
