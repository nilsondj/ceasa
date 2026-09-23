package br.com.fastshop.gan.assistenciatecnica.service;

import br.com.fastshop.gan.assistenciatecnica.domain.EventoFicha;
import br.com.fastshop.gan.assistenciatecnica.domain.FichaTecnica;
import br.com.fastshop.gan.assistenciatecnica.domain.StatusFicha;
import org.springframework.stereotype.Service;

/**
 * Orçamento de conserto — equivalente a {@code OrcamentoAT()}/{@code fn_OrcAT()}
 * (`ganlib2.prg:76492-76750`). Ver
 * docs-claude/business-rules/10a-assistencia-tecnica-devolucao-fornecedor.md, seção 4.
 *
 * <p><b>Achado da Fase 2 preservado, não corrigido aqui</b>: no legado, a aprovação de orçamento é
 * uma ação de um clique de <b>qualquer</b> usuário logado — não há segunda assinatura, alçada por
 * valor, nem verificação de que o aprovador seja diferente de quem lançou. A Fase 2 marcou isso
 * como ponto de validação humana (não como bug confirmado), então esta reescrita replica o
 * comportamento idêntico — ver decisão de design no README antes de adicionar segregação de
 * funções em produção.
 */
@Service
public class OrcamentoAtService {

    private final GeraLogAtService geraLogAtService;

    public OrcamentoAtService(GeraLogAtService geraLogAtService) {
        this.geraLogAtService = geraLogAtService;
    }

    public void lancar(FichaTecnica ficha, String observacao, String usuario) {
        geraLogAtService.registrarEvento(
                ficha, EventoFicha.ORCAMENTO_LANCADO, StatusFicha.EM_APROVACAO_ORCAMENTO, observacao, usuario);
    }

    public void aprovar(FichaTecnica ficha, String usuario) {
        geraLogAtService.registrarEvento(
                ficha, EventoFicha.ORCAMENTO_APROVADO, StatusFicha.TRIAGEM_CONCLUIDA, "Orcamento aprovado", usuario);
    }
}
