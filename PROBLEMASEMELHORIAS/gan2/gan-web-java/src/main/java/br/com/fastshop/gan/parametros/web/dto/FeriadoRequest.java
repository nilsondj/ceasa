package br.com.fastshop.gan.parametros.web.dto;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

public record FeriadoRequest(@NotNull LocalDate data, String descricao) {
}
