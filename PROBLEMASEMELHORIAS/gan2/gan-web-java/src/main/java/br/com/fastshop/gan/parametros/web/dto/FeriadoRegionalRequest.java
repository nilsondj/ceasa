package br.com.fastshop.gan.parametros.web.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record FeriadoRegionalRequest(
        String uf,
        Integer cidadeCodigo,
        @NotNull @Min(1) @Max(12) Integer mes,
        @NotNull @Min(1) @Max(31) Integer dia,
        Integer ano,
        String descricao
) {
}
