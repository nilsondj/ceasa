package br.com.fastshop.gan.diversos.edifrete.web.dto;

import jakarta.validation.constraints.NotEmpty;
import java.util.List;
import java.util.Set;

public record ContagemOcorrenciaRequest(@NotEmpty List<String> numerosNf, @NotEmpty Set<String> filiaisHabilitadas) {
}
