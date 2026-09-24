package br.com.fastshop.gan.listacasamento.homologacao.web.dto;

import br.com.fastshop.gan.listacasamento.homologacao.domain.TipoAprovacaoFicha;
import jakarta.validation.constraints.NotNull;

public record AprovarFichaRequest(@NotNull TipoAprovacaoFicha tipo, boolean autorizado, boolean mdmAtivo,
                                   boolean camposObrigatoriosPreenchidos, Boolean incentivoMpDoBem) {
}
