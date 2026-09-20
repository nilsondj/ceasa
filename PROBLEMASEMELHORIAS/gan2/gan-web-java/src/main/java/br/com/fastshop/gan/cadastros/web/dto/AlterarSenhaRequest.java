package br.com.fastshop.gan.cadastros.web.dto;

import jakarta.validation.constraints.NotBlank;

public record AlterarSenhaRequest(@NotBlank String senhaNova) {
}
