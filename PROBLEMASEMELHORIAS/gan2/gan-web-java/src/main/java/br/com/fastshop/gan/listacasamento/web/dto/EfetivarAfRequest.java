package br.com.fastshop.gan.listacasamento.web.dto;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

public record EfetivarAfRequest(@NotNull Long numeroAf, boolean disponibilidadeEntregaInstala,
                                 boolean disponibilidadePack, boolean produtoForaDeLinha, String origem,
                                 LocalDate dataEntrega) {
}
