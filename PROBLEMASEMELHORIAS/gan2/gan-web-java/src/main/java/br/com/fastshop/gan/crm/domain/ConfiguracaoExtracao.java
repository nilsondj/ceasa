package br.com.fastshop.gan.crm.domain;

import java.util.List;
import java.util.Set;

/**
 * Configuração de uma extração `EXTPESQ` — equivalente aos filtros gravados em
 * {@code EXTPESQ}/{@code DETEXTPESQ} e lidos por {@code extdados.prg}. Ver
 * {@code FiltroExtracaoService}.
 *
 * <p><b>Correção estrutural deliberada (Bug 5 confirmado na Fase 2)</b>: no legado, o array de
 * filtros de "Pesquisas Anteriores" só era populado para os tipos de extração {@code P/S/A/E/F}
 * — os tipos {@code L} (Lista de Casamento) e {@code O} (Ocorrências CRM) tinham blocos de código
 * completamente separados que nunca liam esse filtro, mesmo a tela permitindo configurá-lo para
 * ambos. Aqui {@link #pesquisasAnteriores()} é aplicado por {@code FiltroExtracaoService} da
 * mesma forma para qualquer {@link TipoExtracao} — não há um caminho de código alternativo por
 * tipo que possa "esquecer" de aplicar o filtro.
 */
public record ConfiguracaoExtracao(
        Set<CanalVenda> canaisSelecionados,
        boolean considerarVendaFutura,
        List<FiltroPesquisaAnterior> pesquisasAnteriores
) {
}
