package br.com.fastshop.gan.rh.ponto.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

public record VerificarAcessoRequest(@NotBlank String cracha, @NotBlank String filial, String codigoCargo,
                                      @NotNull LocalDate data, @NotNull Integer minutoAtualDoDia) {
}
