package br.com.fastshop.gan.rh.ponto.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.LocalDateTime;

public record LiberarHeRequest(@NotBlank String cracha, @NotBlank String filial, @NotNull LocalDateTime agora,
                                @NotNull @Positive Integer minutosAdicionais) {
}
