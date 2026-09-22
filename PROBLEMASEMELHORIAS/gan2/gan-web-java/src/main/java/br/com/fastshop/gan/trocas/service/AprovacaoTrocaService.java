package br.com.fastshop.gan.trocas.service;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.trocas.domain.StatusFicha;
import br.com.fastshop.gan.trocas.domain.Troca;
import java.time.LocalDateTime;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Equivalente à "Aprovação-padrão da ficha" de {@code trocas.prg:4708-4899} — decide se um
 * usuário tem alçada para aprovar (liberar) uma ficha de troca/devolução. Ver
 * docs-claude/business-rules/04a-nucleo-fluxo-trocas.md ("Regras de aprovação / alçada").
 *
 * <p><b>Simplificação deliberada em relação ao legado</b> (ver achado 🟡 da Fase 2 — "Regras
 * de alçada de troca não são por valor" — e o ponto de validação humana sobre listas de
 * usuários hardcoded): o legado tem dezenas de exceções por nome de usuário
 * ({@code FABIANA}, {@code ALEXA}, {@code MARIAGB}, {@code JOICELY}, {@code RAQUEL},
 * {@code MEILY}, {@code ALEXPM}, {@code TATIANAA}, {@code MARCELOC}, {@code VALDERES}, entre
 * outras) e por tabela de venda específica. Esta reescrita substitui tudo isso por alçada
 * baseada em papel/grupo do usuário ({@code Usuario.grupo}), com apenas as regras
 * estruturais que o próprio legado documenta como gerais:
 * <ul>
 *   <li>{@code ADMIN} (equivalente a {@code master}) sempre pode aprovar.</li>
 *   <li>Fichas com autorização de fabricante (DOA/SAC) só podem ser aprovadas pelo grupo
 *       {@code SAC}.</li>
 *   <li>Fichas com condição de pagamento restrita (ex.: financiamento BNDES) só podem ser
 *       aprovadas pelo grupo {@code CORPORATIVO}.</li>
 *   <li>Nos demais casos, {@code GERENTE} pode aprovar até uma janela de dias configurável
 *       desde a data da NF ({@code gan.trocas.aprovacao.janela-dias-gerente}, padrão 30 —
 *       mesma janela do legado), ou {@code SAC} sem limite de janela.</li>
 * </ul>
 * A exceção específica do legado — motivos de "Forma de Pagamento/Endereço Errado/
 * Divergência de Estoque/Erro de Impressão" exigindo especificamente o gerente da
 * <i>tabela vendedora</i> (não qualquer gerente) — não é replicada aqui; fica para uma
 * validação futura se o negócio confirmar que ainda é necessária.
 */
@Service
public class AprovacaoTrocaService {

    public static final String GRUPO_ADMIN = "ADMIN";
    public static final String GRUPO_SAC = "SAC";
    public static final String GRUPO_GERENTE = "GERENTE";
    public static final String GRUPO_CORPORATIVO = "CORPORATIVO";

    private final int janelaDiasGerente;

    public AprovacaoTrocaService(@Value("${gan.trocas.aprovacao.janela-dias-gerente:30}") int janelaDiasGerente) {
        this.janelaDiasGerente = janelaDiasGerente;
    }

    /**
     * @param grupoUsuario           grupo/papel do usuário autenticado (ver {@code Usuario.grupo})
     * @param diasDesdeAberturaDaNf  dias corridos desde a data da NF de origem
     * @param condicaoPagamentoRestrita ex.: financiamento BNDES — exige grupo Corporativo
     * @throws RegraNegocioException se a ficha já estiver finalizada/já aprovada, ou se o
     *         usuário não tiver alçada
     */
    public void aprovar(Troca troca, String grupoUsuario, String nomeUsuario, long diasDesdeAberturaDaNf,
                         boolean condicaoPagamentoRestrita) {
        if (troca.isProcessoFinalizado()) {
            throw new RegraNegocioException("Ficha informada já está efetivada!");
        }
        if (troca.getAprovadoPor() != null) {
            throw new RegraNegocioException("Ficha já foi aprovada por " + troca.getAprovadoPor());
        }

        boolean master = GRUPO_ADMIN.equalsIgnoreCase(grupoUsuario);

        if (!master) {
            if (troca.isAutorizacaoFabricante()) {
                if (!GRUPO_SAC.equalsIgnoreCase(grupoUsuario)) {
                    throw new RegraNegocioException(
                            "Aprovação de ficha com autorização de fabricante (DOA/SAC) exige o grupo SAC");
                }
            } else if (condicaoPagamentoRestrita) {
                if (!GRUPO_CORPORATIVO.equalsIgnoreCase(grupoUsuario)) {
                    throw new RegraNegocioException(
                            "Aprovação desta ficha exige o grupo Corporativo/Diretores (condição de pagamento restrita)");
                }
            } else {
                boolean gerenteDentroDoPrazo = GRUPO_GERENTE.equalsIgnoreCase(grupoUsuario)
                        && diasDesdeAberturaDaNf <= janelaDiasGerente;
                boolean sac = GRUPO_SAC.equalsIgnoreCase(grupoUsuario);
                if (!gerenteDentroDoPrazo && !sac) {
                    throw new RegraNegocioException("Usuário sem alçada para aprovar esta ficha (exige gerente "
                            + "dentro de " + janelaDiasGerente + " dias da NF, SAC, ou administrador)");
                }
            }
        }

        troca.setAprovadoPor(nomeUsuario);
        troca.setDataAprovacao(LocalDateTime.now());
        if (troca.getStatus() == StatusFicha.EM_PROCESSO) {
            troca.setStatus(StatusFicha.LIBERADA);
        }
    }
}
