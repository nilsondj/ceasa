package br.com.fastshop.gan.fiscalsaida.service;

import br.com.fastshop.gan.fiscalsaida.domain.ResultadoIcmsSt;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Service;

/**
 * Base de cálculo e valor do ICMS-ST — equivalente à seção final de {@code calc_item_icmsst()}
 * (`ganlib4.prg:53865-53991`). Ver docs-claude/business-rules/02b-calculo-impostos-nfe.md, seção 3.3.
 *
 * <p>Usa {@link ArredondamentoFiscalService#truncar} (equivalente a {@code MyRound}), consistente
 * com a seção 11 da Fase 2 ("praticamente todo o bloco" de ICMS/ICMS-ST usa truncamento).
 *
 * <p><b>Replicação literal não corrigida</b>: o fator de redução de base ({@code fatorReducaoBase})
 * é aplicado tanto sobre a alíquota do ST quanto, de novo, sobre a base final do ST — a Fase 2
 * confirma que isso é intencional no comentário original ("Ajuste da redução da base de cálculo
 * do ICMS ST em operações dentro do estado"), mas marca como merecendo dupla-checagem aritmética
 * antes de assumir como correto. Replicado exatamente como está.
 */
@Service
public class CalculoIcmsStService {

    private static final BigDecimal CEM = new BigDecimal("100");

    private final ArredondamentoFiscalService arredondamento;

    public CalculoIcmsStService(ArredondamentoFiscalService arredondamento) {
        this.arredondamento = arredondamento;
    }

    /**
     * @param fcpSeTipoN            FCP-ST somado à alíquota antes da multiplicação, quando
     *                              {@code ficm_exc->etp_fecp == "N"}; {@code BigDecimal.ZERO}
     *                              quando embutido ({@code "I"}) ou não aplicável
     * @param interestadual         operação interestadual — dispara o recálculo de
     *                              {@code valorIcmsNormal} pela alíquota de ST reduzida
     * @param aliquotaStReduzidaMenorQueNormalComExcecao  {@code true} quando, em operação
     *                              interestadual, a alíquota de ST reduzida é menor que a normal
     *                              **e** a exceção "regra 7" se aplica — troca a base de dedução
     *                              do ICMS normal pela alíquota reduzida em vez da normal
     * @param produtoImune          zera todo o resultado
     */
    public ResultadoIcmsSt calcular(BigDecimal valorProduto, BigDecimal valorIpi, BigDecimal valorFrete,
                                     BigDecimal margSt, BigDecimal aliquotaIcmsNormal, BigDecimal aliquotaSt,
                                     BigDecimal fatorReducaoBase, BigDecimal fcpSeTipoN, boolean interestadual,
                                     boolean aliquotaStReduzidaMenorQueNormalComExcecao, boolean produtoImune) {
        if (produtoImune) {
            return new ResultadoIcmsSt(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        }

        BigDecimal baseMercadoria = valorProduto.add(valorIpi).add(valorFrete);
        BigDecimal valorMva = baseMercadoria.multiply(margSt).divide(CEM, 10, RoundingMode.HALF_UP);
        BigDecimal baseCalcIcmsSt = valorMva.add(baseMercadoria);

        BigDecimal baseIcmsNormal = valorProduto.add(valorFrete);
        BigDecimal valorIcmsNormal = baseIcmsNormal.multiply(aliquotaIcmsNormal)
                .divide(CEM, 10, RoundingMode.HALF_UP);

        if (interestadual) {
            BigDecimal aliquotaStReduzida = aliquotaSt.multiply(fatorReducaoBase);
            if (aliquotaStReduzida.compareTo(aliquotaIcmsNormal) < 0 && aliquotaStReduzidaMenorQueNormalComExcecao) {
                valorIcmsNormal = baseIcmsNormal.multiply(aliquotaStReduzida).divide(CEM, 10, RoundingMode.HALF_UP);
            }
        }

        BigDecimal aliquotaStComFcp = aliquotaSt.add(fcpSeTipoN).multiply(fatorReducaoBase);
        BigDecimal icmsSt = baseCalcIcmsSt.multiply(aliquotaStComFcp).divide(CEM, 10, RoundingMode.HALF_UP)
                .subtract(valorIcmsNormal);
        if (icmsSt.signum() < 0) {
            icmsSt = BigDecimal.ZERO;
        }

        BigDecimal baseCalcIcmsStFinal = baseCalcIcmsSt.multiply(fatorReducaoBase);

        return new ResultadoIcmsSt(arredondamento.truncar(baseCalcIcmsStFinal, 2),
                arredondamento.truncar(icmsSt, 2), arredondamento.truncar(valorIcmsNormal, 2));
    }
}
