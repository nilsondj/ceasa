package br.com.fastshop.gan.normativos.web.dto;

import br.com.fastshop.gan.normativos.domain.TipoNorma;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record CriarNormaRequest(
        @NotNull TipoNorma tipo,
        @NotBlank String titulo,
        String objetivo,
        String texto,
        @NotBlank String autor
) {
}
