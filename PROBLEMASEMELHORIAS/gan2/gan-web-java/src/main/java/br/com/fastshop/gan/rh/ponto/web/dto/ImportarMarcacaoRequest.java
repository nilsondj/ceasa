package br.com.fastshop.gan.rh.ponto.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

public record ImportarMarcacaoRequest(@NotBlank String operacao, @NotBlank String cracha, @NotNull LocalDate data,
                                       @NotNull Integer hora, @NotBlank String tipo,
                                       @NotNull Integer intervaloDescarteSegundos) {
}
