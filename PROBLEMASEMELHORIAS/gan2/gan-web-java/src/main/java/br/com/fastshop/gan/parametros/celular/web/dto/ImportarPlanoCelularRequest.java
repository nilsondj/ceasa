package br.com.fastshop.gan.parametros.celular.web.dto;

import jakarta.validation.constraints.NotEmpty;
import java.util.List;

public record ImportarPlanoCelularRequest(@NotEmpty List<LinhaImportacaoPlanoRequest> linhas) {
}
