package br.com.fastshop.gan.crm.service;

import br.com.fastshop.gan.crm.domain.AcaoPesquisaAnterior;
import br.com.fastshop.gan.crm.domain.ConfiguracaoExtracao;
import br.com.fastshop.gan.crm.domain.FiltroPesquisaAnterior;
import br.com.fastshop.gan.crm.domain.RegistroCandidato;
import br.com.fastshop.gan.crm.domain.ResultadoFiltro;
import java.time.LocalDate;
import org.springframework.stereotype.Service;

/**
 * Motor de filtro de extração de dados para pesquisas de marketing/CRM — equivalente ao núcleo de
 * decisão "incluir ou descartar" repetido em `extdados.prg` (blocos {@code VMBASE_ORA}/
 * {@code VMBASE_LOC}/{@code FRSAID_ORA}/{@code FRSAID_LOC} e o passe extra de serviços do tipo
 * {@code F}). Ver docs-claude/business-rules/10c-crm-correios-normativos-diversos.md, seção 1.
 *
 * <p><b>Correções estruturais deliberadas dos 4 bugs confirmados no consolidado da Fase 2
 * (§1.2) e mais um da própria Fase 2 (§1.3):</b>
 * <ul>
 *   <li><b>Bug 1</b> (canal {@code "U"}/Automação nunca selecionável na tela, vendas descartadas
 *       silenciosamente) — corrigido pelo desenho de {@link br.com.fastshop.gan.crm.domain.CanalVenda},
 *       que inclui {@code AUTOMACAO} como um valor de enum normal.</li>
 *   <li><b>Bug 2</b> (lógica invertida do filtro "Pesquisas Anteriores" quando ação=Listar) —
 *       {@link #avaliar} descarta quando o cliente está <em>fora</em> do período para
 *       {@link AcaoPesquisaAnterior#LISTAR}, não dentro (o legado usava a mesma condição de
 *       {@link AcaoPesquisaAnterior#NAO_LISTAR} para os dois casos).</li>
 *   <li><b>Bug 3</b> ({@code FVF} ignorado nos tipos de Notas de Expedição E/F) — a checagem de
 *       venda futura é única, sem ramificação por {@link br.com.fastshop.gan.crm.domain.TipoExtracao}.</li>
 *   <li><b>Bug 5</b> (filtro "Pesquisas Anteriores" configurável na tela mas ignorado nos tipos
 *       L/O) — ver nota estrutural na Javadoc de {@link ConfiguracaoExtracao}.</li>
 *   <li><b>Bug 6</b> (log de descarte ausente no passe extra de serviços do tipo F) — todo
 *       descarte deste método sempre retorna um motivo (ver {@link ResultadoFiltro}); não há
 *       caminho de código que descarte sem produzir o motivo.</li>
 * </ul>
 *
 * <p><b>Não corrigido aqui (Bug 4, específico de acesso a dados físico)</b>: o bug de
 * {@code FRSAID} posicionado em registro residual ao gravar {@code DTENTREGA} é uma consequência
 * de não checar o retorno de {@code DbSeek()} antes de ler campos do alias — esta reescrita não
 * tem esse problema por construção, já que {@link RegistroCandidato} é montado por quem chama a
 * partir de uma consulta já resolvida, nunca de um cursor físico reposicionável.
 */
@Service
public class FiltroExtracaoService {

    public ResultadoFiltro avaliar(RegistroCandidato registro, ConfiguracaoExtracao config) {
        if (!config.canaisSelecionados().contains(registro.canalVenda())) {
            return ResultadoFiltro.descartado("Canal de venda nao selecionado: " + registro.canalVenda());
        }

        if (registro.vendaFutura() && !config.considerarVendaFutura()) {
            return ResultadoFiltro.descartado("Venda futura nao deve ser considerada (FVF=N)");
        }

        for (FiltroPesquisaAnterior filtro : config.pesquisasAnteriores()) {
            LocalDate dataRecebimento = registro.datasRecebimentoPesquisasAnteriores().get(filtro.idPesquisa());
            boolean dentroDoPeriodo = dataRecebimento != null
                    && !dataRecebimento.isBefore(filtro.periodoInicio())
                    && !dataRecebimento.isAfter(filtro.periodoFim());

            if (filtro.acao() == AcaoPesquisaAnterior.NAO_LISTAR && dentroDoPeriodo) {
                return ResultadoFiltro.descartado(
                        "Pesquisa anterior " + filtro.idPesquisa() + " marcada Nao Listar no periodo (regra N)");
            }
            if (filtro.acao() == AcaoPesquisaAnterior.LISTAR && !dentroDoPeriodo) {
                return ResultadoFiltro.descartado(
                        "Pesquisa anterior " + filtro.idPesquisa() + " marcada Listar, cliente fora do periodo (regra S)");
            }
        }

        return ResultadoFiltro.incluido();
    }
}
