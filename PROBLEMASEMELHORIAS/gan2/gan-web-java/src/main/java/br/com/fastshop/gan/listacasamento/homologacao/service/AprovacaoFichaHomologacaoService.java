package br.com.fastshop.gan.listacasamento.homologacao.service;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.listacasamento.homologacao.domain.FichaHomologacao;
import br.com.fastshop.gan.listacasamento.homologacao.domain.TipoAprovacaoFicha;
import java.time.LocalDate;
import org.springframework.stereotype.Service;

/**
 * Aprovação da Ficha de Homologação de Produto — equivalente ao bloco {@code xmn==6} de
 * {@code est1_2()} (`ganlib6.prg:5240-5445`). Ver
 * docs-claude/business-rules/11c-ficha-homologacao-codigo-barras.md, seção 1.
 *
 * <p><b>Replicação literal não corrigida (achado da Fase 2, §1.2, ponto de validação humana #1)</b>:
 * a aprovação é **paralela, não sequencial** — cada tipo é gravado independentemente, sem exigir
 * que outro já exista. A própria Fase 2 não confirma se essa ausência de ordem é intencional ou
 * uma lacuna histórica; esta reescrita replica o comportamento paralelo tal como está, não impõe
 * uma ordem "Comercial → Financeiro → Cadastro → Contábil" por suposição.
 */
@Service
public class AprovacaoFichaHomologacaoService {

    /**
     * @param autorizado resolvido por quem chama (papel/grupo do usuário — ver correção
     *                    deliberada na Javadoc de {@link FichaHomologacao})
     * @throws RegraNegocioException se o MDM corporativo estiver ativo (aprovações só pelo MDM),
     *         se os campos obrigatórios da ficha não estiverem preenchidos, ou se o usuário não
     *         estiver autorizado para o tipo de aprovação
     */
    public void aprovar(FichaHomologacao ficha, TipoAprovacaoFicha tipo, String usuario, boolean autorizado,
                         boolean mdmAtivo, boolean camposObrigatoriosPreenchidos) {
        if (mdmAtivo) {
            throw new RegraNegocioException("MDM ATIVO... Aprovacoes somente pelo sistema MDM");
        }
        if (!camposObrigatoriosPreenchidos) {
            throw new RegraNegocioException("CAMPOS NAO PREENCHIDOS");
        }
        if (!autorizado) {
            throw new RegraNegocioException("Usuario nao autorizado para esta aprovacao");
        }
        if (ficha.temAprovacao(tipo)) {
            return;
        }
        gravar(ficha, tipo, usuario);
    }

    /** Aprovação contábil também registra se o produto terá o incentivo da MP do Bem ({@code HAP_ISENTO}). */
    public void aprovarContabil(FichaHomologacao ficha, String usuario, boolean autorizado, boolean mdmAtivo,
                                 boolean camposObrigatoriosPreenchidos, boolean incentivoMpDoBem) {
        aprovar(ficha, TipoAprovacaoFicha.CONTABIL, usuario, autorizado, mdmAtivo, camposObrigatoriosPreenchidos);
        ficha.setIncentivoMpDoBem(incentivoMpDoBem);
    }

    private void gravar(FichaHomologacao ficha, TipoAprovacaoFicha tipo, String usuario) {
        LocalDate hoje = LocalDate.now();
        switch (tipo) {
            case COMERCIAL -> {
                ficha.setUsuarioAprovacaoComercial(usuario);
                ficha.setDataAprovacaoComercial(hoje);
            }
            case CADASTRO -> {
                ficha.setUsuarioAprovacaoCadastro(usuario);
                ficha.setDataAprovacaoCadastro(hoje);
            }
            case FINANCEIRA -> {
                ficha.setUsuarioAprovacaoFinanceira(usuario);
                ficha.setDataAprovacaoFinanceira(hoje);
            }
            case CONTABIL -> {
                ficha.setUsuarioAprovacaoContabil(usuario);
                ficha.setDataAprovacaoContabil(hoje);
            }
        }
    }
}
