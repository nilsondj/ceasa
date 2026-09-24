package br.com.fastshop.gan.crm.domain;

import java.time.LocalDate;

/**
 * Um filtro "Pesquisas Anteriores" configurado na extração — equivalente a uma linha de
 * {@code aPesquisas} (`extdados.prg`). Ver {@code FiltroExtracaoService}.
 */
public record FiltroPesquisaAnterior(String idPesquisa, AcaoPesquisaAnterior acao, LocalDate periodoInicio,
                                      LocalDate periodoFim) {
}
