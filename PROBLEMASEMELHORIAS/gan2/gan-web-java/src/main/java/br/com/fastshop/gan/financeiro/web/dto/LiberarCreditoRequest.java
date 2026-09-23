package br.com.fastshop.gan.financeiro.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import java.util.Set;

public record LiberarCreditoRequest(
        @NotEmpty Set<String> tabelasAlcada,
        @NotEmpty Set<String> filiaisAlcada,
        @NotBlank String filialLiberacao,
        @NotBlank String usuarioLiberacao
) {
}
