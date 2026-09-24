package br.com.fastshop.gan.listacasamento.service;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.listacasamento.domain.ItemListaCasamento;
import br.com.fastshop.gan.listacasamento.domain.ResultadoValidacaoAf;
import java.time.LocalDate;
import org.springframework.stereotype.Service;

/**
 * Valida se um item pode ter Autorização de Faturamento (AF) gerada ou devolução processada —
 * equivalente a {@code lstPodeAFDEV()} (`lcasam.prg:1646-1727`). Ver
 * docs-claude/business-rules/11a-lista-casamento-ciclo-vida.md, seção 5.1.
 */
@Service
public class AutorizacaoFaturamentoService {

    public ResultadoValidacaoAf validarParaAf(ItemListaCasamento item) {
        boolean jaRetirado = item.getNotaFiscalRemessa() != null && item.getNotaFiscalRemessa() > 0;
        if (jaRetirado) {
            throw new RegraNegocioException("Este item ja foi retirado e nao tem porque emitir uma AF");
        }
        boolean afJaConfirmada = item.getAf() != null && item.getAf() > 0 && item.isAutorizacaoEfetivada();
        if (afJaConfirmada) {
            return ResultadoValidacaoAf.requerConfirmacao(
                    "Este item ja possui a AF " + item.getAf() + " e ja esta autorizada a entrega. "
                            + "Se voce continuar a Autorizacao de Faturamento anterior sera cancelada. "
                            + "Continuar assim mesmo?");
        }
        return ResultadoValidacaoAf.criarLivre();
    }

    /**
     * @throws RegraNegocioException se a filial estiver desativada, se a entrega já tiver sido
     *         autorizada ao cliente (deve seguir pelo módulo de Trocas), ou se a NF de venda não
     *         estiver aprovada pela SEFAZ nem emitida em contingência
     */
    public void validarParaDevolucao(ItemListaCasamento item, boolean filialDesativada,
                                      boolean nfAprovadaSefazOuContingencia) {
        if (filialDesativada) {
            throw new RegraNegocioException(
                    "Esta filial esta desativada, utilize o modulo CHECKLIST para fazer a devolucao");
        }
        if (item.isAutorizacaoEfetivada()) {
            throw new RegraNegocioException(
                    "Este produto foi autorizado a ser entregue pelos noivos e nao pode mais ser "
                            + "devolvido. Utilize o modulo de Trocas para fazer o Check List.");
        }
        if (!nfAprovadaSefazOuContingencia) {
            throw new RegraNegocioException("NF nao aprovada pelo SEFAZ e nem emitida em Contingencia");
        }
    }
}
