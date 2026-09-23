package br.com.fastshop.gan.financeiro.service;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.financeiro.domain.AlcadaCredito;
import br.com.fastshop.gan.financeiro.domain.TituloReceber;
import java.util.Set;
import org.springframework.stereotype.Service;

/**
 * Transferência de titularidade de um crédito de devolução entre clientes — equivalente a
 * {@code movcredito.prg} ("Troca de crédito para clientes", Luiz Panegassi, 2010). Ver
 * docs-claude/business-rules/07a-contas-receber-liberacao-credito.md, seção "Movimentação Manual
 * de Titularidade de Crédito".
 *
 * <p><b>Correção deliberada em relação ao legado (achado 🔴 da Fase 2)</b>: o programa original
 * transfere o título sem qualquer verificação de alçada — o único controle era a restrição de
 * acesso ao menu (originalmente liberado só para uma usuária específica) e um log textual pós-
 * fato. Esta reescrita exige a mesma verificação de alçada por tabela usada em
 * {@code LiberacaoCreditoService} (via {@link AlcadaCreditoService#temAlcadaParaTabela}), já que
 * não há justificativa de negócio documentada para um controle mais fraco aqui do que na
 * liberação de crédito comum. Ver decisão de design no README.
 */
@Service
public class TransferenciaTitularidadeCreditoService {

    private static final Set<String> TIPOS_DOCUMENTO_PERMITIDOS = Set.of("DV", "MD", "R2");

    private final AlcadaCreditoService alcadaService;

    public TransferenciaTitularidadeCreditoService(AlcadaCreditoService alcadaService) {
        this.alcadaService = alcadaService;
    }

    /**
     * @throws RegraNegocioException se o tipo de documento não for DV/MD/R2, o título já tiver
     *         sido usado (baixado, com usuário de baixa, valor pago ou data de pagamento
     *         preenchidos), o cliente informado não bater com o cliente atual do título, ou o
     *         operador não tiver alçada para a tabela do título
     */
    public void transferir(TituloReceber titulo, String codigoClienteEsperado, String novoCodigoCliente,
                            AlcadaCredito alcadaOperador) {
        if (!TIPOS_DOCUMENTO_PERMITIDOS.contains(titulo.getTipoDocumento())) {
            throw new RegraNegocioException("O tipo de nota deve ser DV ou MD ou R2");
        }
        if (titulo.isBaixado()) {
            throw new RegraNegocioException("Nota ja foi baixada! - (baix)");
        }
        if (!titulo.isUsuarioBaixaVazio()) {
            throw new RegraNegocioException("Nota ja foi baixada! - (user)");
        }
        if (titulo.getValorPago() != null && titulo.getValorPago().signum() != 0) {
            throw new RegraNegocioException("Nota ja foi baixada! - (valpg)");
        }
        if (titulo.getDataPagamento() != null) {
            throw new RegraNegocioException("Nota ja foi baixada! - (dtpgto)");
        }
        if (!titulo.getCodigoCliente().equals(codigoClienteEsperado)) {
            throw new RegraNegocioException("Cliente informado difere do Cliente da Nota");
        }
        if (!alcadaService.temAlcadaParaTabela(alcadaOperador, titulo.getTabela())) {
            throw new RegraNegocioException(
                    "Usuario sem alcada para transferir credito na tabela " + titulo.getTabela());
        }

        titulo.setCodigoCliente(novoCodigoCliente);
    }
}
