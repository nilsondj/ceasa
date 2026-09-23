package br.com.fastshop.gan.financeiro.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;

public record TituloReceberRequest(
        @NotNull Integer empresa,
        @NotBlank String filial,
        @NotBlank String numeroDocumento,
        @NotBlank String serie,
        @NotBlank String tipoDocumento,
        @NotBlank String codigoCliente,
        @NotBlank String tabela,
        @NotNull BigDecimal valor,
        BigDecimal juros,
        BigDecimal desconto,
        BigDecimal encargoCobrado,
        BigDecimal encargoPago,
        @NotNull LocalDate dataEmissao,
        @NotNull LocalDate dataVencimento
) {
}
