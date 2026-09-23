package br.com.fastshop.gan.comissoes.web.dto;

import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;

public record AcrescimoTetoRequest(
        @NotNull BigDecimal faturamentoCiclo,
        @NotNull BigDecimal teto,
        @NotNull LocalDate data
) {
}
