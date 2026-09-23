package br.com.fastshop.gan.assistenciatecnica.service;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.assistenciatecnica.domain.EventoFicha;
import br.com.fastshop.gan.assistenciatecnica.domain.FichaTecnica;
import br.com.fastshop.gan.assistenciatecnica.domain.StatusFicha;
import org.springframework.stereotype.Service;

/**
 * Triagem e re-triagem da ficha técnica — equivalente a {@code TriagemAT()}
 * (`ganlib2.prg:76084-76489`). Ver
 * docs-claude/business-rules/10a-assistencia-tecnica-devolucao-fornecedor.md, seção 3.
 *
 * <p><b>Nomenclatura preservada do legado (não é bug, é comportamento documentado)</b>: os campos
 * "sem sufixo" ({@link FichaTecnica#getClassificacaoTriagem()}) sempre contêm a classificação
 * <em>mais recente</em>; o campo {@code _anterior} só é preenchido na <b>primeira</b> retriagem e
 * fica congelado depois disso — uma 3ª, 4ª... retriagem perde o histórico intermediário, exatamente
 * como no legado (`ganlib2.prg:76161-76182,76428-76437`).
 *
 * <p><b>Inconsistência de evento preservada do legado</b>: retriagem grava evento
 * {@link EventoFicha#RETRIAGEM_REALIZADA} apenas quando a classificação muda; se a retriagem só
 * atualiza observações sem mudar a classe, o evento gravado continua sendo
 * {@link EventoFicha#TRIAGEM_REALIZADA}, indistinguível de uma 1ª triagem no histórico
 * (`ganlib2.prg:76458-76470`) — comportamento documentado como achado da Fase 2, não corrigido
 * aqui (ver decisão de design no README).
 */
@Service
public class TriagemService {

    private static final int CLASSE_UNICA_DOACAO_SAC = 1;

    private final GeraLogAtService geraLogAtService;

    public TriagemService(GeraLogAtService geraLogAtService) {
        this.geraLogAtService = geraLogAtService;
    }

    /**
     * @param usuarioComPermissaoAlterarTriagem equivalente a estar na régua {@code _PERMALTRIAGEM}
     *                                          ou ser {@code master}
     * @throws RegraNegocioException se a ficha estiver "Em terceiros", se já tiver sido triada e
     *         o usuário não tiver permissão de re-triagem, ou se a ficha nasceu com doação SAC e a
     *         classificação não for {@code 1} (sem a permissão especial)
     */
    public void classificar(FichaTecnica ficha, int novaClassificacao, boolean dentroRegra, String motivo,
                             boolean usuarioComPermissaoAlterarTriagem, String usuario) {
        if (ficha.getStatusFicha() == StatusFicha.EM_TERCEIROS) {
            throw new RegraNegocioException("Produto encontra-se em terceiros. Triagem nao pode ser realizada");
        }
        if (ficha.isTriada() && !usuarioComPermissaoAlterarTriagem) {
            throw new RegraNegocioException("Ficha ja triada - usuario sem permissao para alterar triagem");
        }
        if (ficha.isDoacaoSac() && novaClassificacao != CLASSE_UNICA_DOACAO_SAC && !usuarioComPermissaoAlterarTriagem) {
            throw new RegraNegocioException("Ficha com doacao SAC so aceita classificacao de triagem 1");
        }
        if (motivo == null || motivo.isBlank()) {
            throw new RegraNegocioException("Necessario escolher um motivo");
        }

        boolean eraTriada = ficha.isTriada();
        int classificacaoAntes = ficha.getClassificacaoTriagem();

        if (eraTriada && !ficha.isRetriada()) {
            ficha.setClassificacaoTriagemAnterior(classificacaoAntes);
            ficha.setRetriada(true);
        }
        ficha.setClassificacaoTriagem(novaClassificacao);
        ficha.setDentroRegra(dentroRegra ? "S" : "N");
        ficha.setTriada(true);

        boolean classificacaoMudou = eraTriada && classificacaoAntes != novaClassificacao;
        EventoFicha evento = (eraTriada && classificacaoMudou)
                ? EventoFicha.RETRIAGEM_REALIZADA
                : EventoFicha.TRIAGEM_REALIZADA;

        geraLogAtService.registrarEvento(ficha, evento, StatusFicha.TRIAGEM_CONCLUIDA, motivo, usuario);
    }
}
