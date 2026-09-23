package br.com.fastshop.gan.fiscalentrada.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;

public record ConfirmarRecolhimentoRequest(
        @NotBlank String cnpjFornecedor,
        @NotBlank String numeroNotaFiscal,
        @NotNull LocalDate dataEmissaoNota,
        @NotBlank String codigoProduto,
        @NotNull BigDecimal valorSt,
        LocalDate dataPagamento
) {
}
