package br.com.fastshop.gan.financeiro.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import java.util.Set;

public record TransferenciaTitularidadeRequest(
        @NotBlank String codigoClienteEsperado,
        @NotBlank String novoCodigoCliente,
        @NotEmpty Set<String> tabelasAlcada,
        @NotEmpty Set<String> filiaisAlcada
) {
}
