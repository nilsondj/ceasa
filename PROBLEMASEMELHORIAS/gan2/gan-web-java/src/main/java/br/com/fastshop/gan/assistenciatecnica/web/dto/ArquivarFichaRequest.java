package br.com.fastshop.gan.assistenciatecnica.web.dto;

import br.com.fastshop.gan.assistenciatecnica.domain.EventoFicha;
import br.com.fastshop.gan.assistenciatecnica.domain.StatusFicha;
import jakarta.validation.constraints.NotNull;

public record ArquivarFichaRequest(
        @NotNull EventoFicha evento,
        @NotNull StatusFicha status,
        String observacao
) {
}
