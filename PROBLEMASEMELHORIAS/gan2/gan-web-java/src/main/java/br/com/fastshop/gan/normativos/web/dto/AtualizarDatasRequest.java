package br.com.fastshop.gan.normativos.web.dto;

import java.time.LocalDate;

public record AtualizarDatasRequest(LocalDate dataVigencia, LocalDate dataDivulgacao, boolean usuarioAutorizado) {
}
