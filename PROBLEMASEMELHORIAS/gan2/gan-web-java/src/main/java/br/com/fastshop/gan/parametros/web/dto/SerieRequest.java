package br.com.fastshop.gan.parametros.web.dto;

import jakarta.validation.constraints.NotBlank;

public record SerieRequest(@NotBlank String serieAtual) {
}
