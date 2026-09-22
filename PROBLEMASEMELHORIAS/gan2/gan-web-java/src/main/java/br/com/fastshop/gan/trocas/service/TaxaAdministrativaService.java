package br.com.fastshop.gan.trocas.service;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.trocas.domain.StatusFicha;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Cálculo do valor-piso de crédito/desconto (RCT_VR) quando a ficha fica em
 * {@link StatusFicha#SEM_EMBALAGEM}, {@link StatusFicha#ABERTO} ou
 * {@link StatusFicha#LACRADO_MAIS_45_DIAS} — equivalente ao trecho de {@code AcaoProc} em
 * `trocas.prg:4903-4958`. Ver docs-claude/business-rules/04a-nucleo-fluxo-trocas.md
 * ("Cobrança de taxa administrativa / valor de crédito (RCT_VR)").
 *
 * <p><b>Mudanças deliberadas em relação ao legado:</b>
 * <ul>
 *   <li>Os percentuais (10%/30%/27,1%) são configuráveis
 *       ({@code gan.trocas.taxa-administrativa.*}), não constantes fixas no código — ver
 *       ponto de validação humana 🔴 na Fase 2 sobre a vigência desses percentuais.</li>
 *   <li>A lista de "usuários privilegiados" hardcoded por nome
 *       ({@code FLAVIOAM__MARIAGB_JOICELY_...}) foi substituída por um parâmetro booleano
 *       {@code usuarioPrivilegiado} que quem chama resolve a partir do papel/grupo do usuário
 *       autenticado — ver {@code AprovacaoTrocaService} e achado 🟡 da Fase 2 sobre
 *       hardcoding de identidade.</li>
 *   <li>O legado, quando o valor baixava mais de R$ 2,00 sem justificativa, gravava
 *       automaticamente um texto padrão ("O Aprovador nao informou porque baixou..."). Aqui a
 *       operação é simplesmente rejeitada — a justificativa é obrigatória de verdade, não
 *       preenchida silenciosamente pelo sistema.</li>
 * </ul>
 */
@Service
public class TaxaAdministrativaService {

    private static final BigDecimal TOLERANCIA_SEM_JUSTIFICATIVA = new BigDecimal("2.00");
    private static final int JUSTIFICATIVA_MINIMO_CARACTERES = 6;

    private final BigDecimal percentualSemEmbalagem;
    private final BigDecimal percentualAbertoPadrao;
    private final BigDecimal percentualTributosLacradoMais45Dias;

    public TaxaAdministrativaService(
            @Value("${gan.trocas.taxa-administrativa.percentual-sem-embalagem:10}") BigDecimal percentualSemEmbalagem,
            @Value("${gan.trocas.taxa-administrativa.percentual-aberto:30}") BigDecimal percentualAbertoPadrao,
            @Value("${gan.trocas.taxa-administrativa.percentual-tributos-lacrado-45-dias:27.1}")
            BigDecimal percentualTributosLacradoMais45Dias) {
        this.percentualSemEmbalagem = percentualSemEmbalagem;
        this.percentualAbertoPadrao = percentualAbertoPadrao;
        this.percentualTributosLacradoMais45Dias = percentualTributosLacradoMais45Dias;
    }

    /**
     * @param status              status atual da ficha (deve ser SEM_EMBALAGEM, ABERTO ou
     *                            LACRADO_MAIS_45_DIAS; qualquer outro retorna zero)
     * @param valorProduto        valor do produto devolvido (base para taxa administrativa)
     * @param valorTotalNf        valor total da NF original (base para os 27,1% de tributos)
     * @param percentualPersonalizado percentual ajustado manualmente (0-30%), só considerado
     *                            quando {@code status == ABERTO} — {@code null} usa o padrão
     */
    public BigDecimal calcularValorMinimo(StatusFicha status, BigDecimal valorProduto, BigDecimal valorTotalNf,
                                           BigDecimal percentualPersonalizado) {
        if (status == StatusFicha.LACRADO_MAIS_45_DIAS) {
            return percentual(valorTotalNf, percentualTributosLacradoMais45Dias);
        }
        if (status == StatusFicha.ABERTO) {
            BigDecimal percentual = percentualPersonalizado != null ? percentualPersonalizado : percentualAbertoPadrao;
            return percentual(valorProduto, percentual);
        }
        if (status == StatusFicha.SEM_EMBALAGEM) {
            return percentual(valorProduto, percentualSemEmbalagem);
        }
        return BigDecimal.ZERO;
    }

    /**
     * @throws RegraNegocioException se o valor informado ficar abaixo do piso e o usuário não
     *         for privilegiado, ou se faltar justificativa (mínimo de 6 caracteres) quando a
     *         diferença ultrapassa R$ 2,00.
     */
    public void validarValorCredito(BigDecimal valorInformado, BigDecimal valorMinimo,
                                     boolean usuarioPrivilegiado, String justificativa) {
        if (valorInformado.compareTo(valorMinimo) >= 0) {
            return;
        }
        if (!usuarioPrivilegiado) {
            throw new RegraNegocioException(
                    "Valor de crédito abaixo do mínimo calculado (" + valorMinimo + ") exige aprovador privilegiado");
        }
        BigDecimal diferenca = valorMinimo.subtract(valorInformado);
        if (diferenca.compareTo(TOLERANCIA_SEM_JUSTIFICATIVA) > 0) {
            if (justificativa == null || justificativa.trim().length() < JUSTIFICATIVA_MINIMO_CARACTERES) {
                throw new RegraNegocioException("Justificativa obrigatória (mínimo " + JUSTIFICATIVA_MINIMO_CARACTERES
                        + " caracteres) para baixar o valor de crédito em mais de R$ " + TOLERANCIA_SEM_JUSTIFICATIVA
                        + " abaixo do mínimo calculado");
            }
        }
    }

    private BigDecimal percentual(BigDecimal base, BigDecimal percentual) {
        return base.multiply(percentual).divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);
    }
}
