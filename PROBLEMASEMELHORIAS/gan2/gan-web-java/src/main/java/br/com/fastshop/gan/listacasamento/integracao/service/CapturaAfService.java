package br.com.fastshop.gan.listacasamento.integracao.service;

import br.com.fastshop.gan.listacasamento.domain.ItemListaCasamento;
import br.com.fastshop.gan.listacasamento.domain.ListaCasamento;
import br.com.fastshop.gan.listacasamento.integracao.domain.ResultadoCapturaAf;
import br.com.fastshop.gan.listacasamento.integracao.domain.SolicitacaoAfSite;
import br.com.fastshop.gan.listacasamento.integracao.domain.StatusEventoAf;
import br.com.fastshop.gan.listacasamento.service.EfetivacaoAfService;
import org.springframework.stereotype.Service;

/**
 * Fluxo Site → GAN — equivalente a {@code CapturaAF()} (`internet.prg:5249-5576`), passos 4-5. Ver
 * docs-claude/business-rules/11b-lista-casamento-integracao-site-servicos.md, seção 3.
 *
 * <p>Replica literalmente a ordem das três condições de bloqueio do legado (decisão de design — a
 * Fase 2 não marca essa ordem como bug, apenas descreve o comportamento): nota já devolvida vence
 * remessa ativa, que vence a checagem de estoque. {@link VerificacaoEstoqueAfClient} e a busca do
 * item/lista por {@code NCODSITE+NCOD+NSEQ} são responsabilidade do chamador (porta sem
 * implementação nesta versão, ver README) — este serviço recebe o {@link ItemListaCasamento} e a
 * {@link ListaCasamento} já resolvidos.
 */
@Service
public class CapturaAfService {

    private final GravaStatusAfService gravaStatusAfService;
    private final EfetivacaoAfService efetivacaoAfService;

    public CapturaAfService(GravaStatusAfService gravaStatusAfService, EfetivacaoAfService efetivacaoAfService) {
        this.gravaStatusAfService = gravaStatusAfService;
        this.efetivacaoAfService = efetivacaoAfService;
    }

    public ResultadoCapturaAf processar(SolicitacaoAfSite solicitacao, ItemListaCasamento item,
                                         ListaCasamento lista, VerificacaoEstoqueAfClient estoqueClient,
                                         String filial) {
        if (item.getNotaFiscalDevolvida() != null) {
            gravaStatusAfService.registrar(item, lista, StatusEventoAf.NOTA_DEVOLVIDA);
            return ResultadoCapturaAf.bloqueado("Nota fiscal de venda ja devolvida (NNFDV preenchido)");
        }
        if (item.getNotaFiscalRemessa() != null && solicitacao.remessaAtivaNaoCancelada()) {
            gravaStatusAfService.registrar(item, lista, StatusEventoAf.NF_REMESSA_EMITIDA);
            return ResultadoCapturaAf.bloqueado("Remessa ja emitida para este item (NNFREM preenchido)");
        }
        if (!estoqueClient.temEstoqueDisponivel(item.getCodigoProduto(), filial)) {
            // cStatusItem := "11" antes de EfetivarAF: força cOrigem="E" independente da origem
            // original da solicitação — ganlib3.prg via internet.prg:5487,5504.
            efetivacaoAfService.cancelarPelosNoivos(item);
            gravaStatusAfService.registrar(item, lista, StatusEventoAf.CANCELADA_PELOS_NOIVOS);
            return ResultadoCapturaAf.bloqueado("Sem estoque disponivel (Verifica_estoque_AF)");
        }
        return ResultadoCapturaAf.criarLivreParaEfetivar();
    }
}
