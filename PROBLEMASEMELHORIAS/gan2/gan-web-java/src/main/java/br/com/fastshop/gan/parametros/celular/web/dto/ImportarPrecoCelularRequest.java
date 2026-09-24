package br.com.fastshop.gan.parametros.celular.web.dto;

import jakarta.validation.constraints.NotEmpty;
import java.util.List;

public record ImportarPrecoCelularRequest(@NotEmpty List<LinhaImportacaoPrecoRequest> linhas) {
}
