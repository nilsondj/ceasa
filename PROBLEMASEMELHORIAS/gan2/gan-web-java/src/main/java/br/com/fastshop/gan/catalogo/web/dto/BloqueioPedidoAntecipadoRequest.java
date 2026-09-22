package br.com.fastshop.gan.catalogo.web.dto;

import jakarta.validation.constraints.NotNull;

public record BloqueioPedidoAntecipadoRequest(@NotNull Integer statusDisponibilidadeFornecedor) {
}
