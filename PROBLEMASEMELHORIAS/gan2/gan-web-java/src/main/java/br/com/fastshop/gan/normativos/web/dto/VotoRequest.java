package br.com.fastshop.gan.normativos.web.dto;

import jakarta.validation.constraints.NotBlank;

public record VotoRequest(@NotBlank String nomeAprovador, boolean aprovado) {
}
