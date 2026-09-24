package br.com.fastshop.gan.crm.web.dto;

import br.com.fastshop.gan.crm.domain.AcaoPesquisaAnterior;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

public record FiltroPesquisaAnteriorRequest(
        @NotBlank String idPesquisa,
        @NotNull AcaoPesquisaAnterior acao,
        @NotNull LocalDate periodoInicio,
        @NotNull LocalDate periodoFim
) {
}
