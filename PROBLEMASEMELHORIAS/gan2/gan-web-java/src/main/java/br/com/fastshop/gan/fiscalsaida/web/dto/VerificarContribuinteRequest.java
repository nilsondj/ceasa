package br.com.fastshop.gan.fiscalsaida.web.dto;

import br.com.fastshop.gan.cadastros.domain.TipoPessoa;
import jakarta.validation.constraints.NotNull;

public record VerificarContribuinteRequest(@NotNull TipoPessoa tipoPessoa, String inscricaoEstadual,
                                            boolean isento, boolean modoPaf, boolean operadorLogistico) {
}
