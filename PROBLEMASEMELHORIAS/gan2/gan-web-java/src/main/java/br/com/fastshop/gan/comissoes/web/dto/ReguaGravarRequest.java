package br.com.fastshop.gan.comissoes.web.dto;

import jakarta.validation.constraints.NotEmpty;
import java.util.List;

public record ReguaGravarRequest(@NotEmpty List<String> valores) {
}
