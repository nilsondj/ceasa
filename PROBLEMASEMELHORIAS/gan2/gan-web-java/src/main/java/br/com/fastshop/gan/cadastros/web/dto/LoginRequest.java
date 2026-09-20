package br.com.fastshop.gan.cadastros.web.dto;

import jakarta.validation.constraints.NotBlank;

public record LoginRequest(@NotBlank String codigoUsuario, @NotBlank String senha) {
}
