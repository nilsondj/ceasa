package br.com.fastshop.gan.listacasamento.integracao.web.dto;

import jakarta.validation.constraints.NotNull;

public record RegistrarStatusAfRequest(@NotNull String codigoStatus) {
}
