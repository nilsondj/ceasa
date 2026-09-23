package br.com.fastshop.gan.financeiro.web.dto;

import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;

public record BaixaManualRequest(
        @NotNull BigDecimal valorAplicado,
        LocalDate dataPagamento,
        String banco,
        String instrucao
) {
}
