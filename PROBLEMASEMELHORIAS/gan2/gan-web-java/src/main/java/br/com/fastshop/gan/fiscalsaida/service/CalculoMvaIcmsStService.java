package br.com.fastshop.gan.fiscalsaida.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Service;

/**
 * Cálculo da MVA (Margem de Valor Agregado) e "MVA ajustada" para ICMS-ST — núcleo de
 * {@code calc_item_icmsst()} (`ganlib4.prg:53691-54005`). Ver
 * docs-claude/business-rules/02b-calculo-impostos-nfe.md, seção 3.2.
 *
 * <p>Usa {@link ArredondamentoFiscalService#arredondarPadrao} (equivalente a {@code ROUND()}
 * nativo, maiúsculo no código-fonte original) — diferente do restante do bloco de ICMS-ST, que
 * usa truncamento (ver {@link CalculoIcmsStService}).
 */
@Service
public class CalculoMvaIcmsStService {

    private static final BigDecimal CEM = new BigDecimal("100");

    private final ArredondamentoFiscalService arredondamento;

    public CalculoMvaIcmsStService(ArredondamentoFiscalService arredondamento) {
        this.arredondamento = arredondamento;
    }

    /**
     * Operação interna (mesma UF origem/destino). {@code ajusteRegionalAplicavel} — filial
     * {@code "2F"} (CD Espírito Santo) ou regra de exceção tipo 8 — dispara o recálculo da MVA
     * pela fórmula de ajuste; caso contrário, a MVA cadastrada é usada sem alteração.
     */
    public BigDecimal calcularOperacaoInterna(BigDecimal margCadastrada, boolean ajusteRegionalAplicavel,
                                               BigDecimal aliquotaIcmsEntrada, BigDecimal maxSubtribOuIcm) {
        if (!ajusteRegionalAplicavel) {
            return margCadastrada;
        }
        BigDecimal fator1 = BigDecimal.ONE.add(margCadastrada.divide(CEM, 10, RoundingMode.HALF_UP));
        BigDecimal fator2 = BigDecimal.ONE.subtract(aliquotaIcmsEntrada.divide(CEM, 10, RoundingMode.HALF_UP));
        BigDecimal fator3 = BigDecimal.ONE.subtract(maxSubtribOuIcm.divide(CEM, 10, RoundingMode.HALF_UP));
        BigDecimal resultado = fator1.multiply(fator2).divide(fator3, 10, RoundingMode.HALF_UP)
                .subtract(BigDecimal.ONE).multiply(CEM);
        return arredondamento.arredondarPadrao(resultado, 2);
    }

    /**
     * "MVA ajustada" interestadual (Convênio ICMS 35/2011, cláusula segunda):
     * {@code [(1+MVA original) × (1−Alíq.interestadual) / (1−Alíq.interna destino)] − 1}.
     *
     * @param aliquotaIcmsCalculada  {@code esubtrib * fatorBC} (ou {@code esubtrib} puro, exceção
     *                               "regra 5" — resolvido pelo chamador)
     * @param semAjuste              exceção "regra 6" — força o retorno da MVA original sem ajuste
     */
    public BigDecimal calcularAjustadaInterestadual(BigDecimal margOriginal, BigDecimal aliquotaIcmsOriginal,
                                                      BigDecimal aliquotaIcmsCalculada, boolean semAjuste) {
        if (semAjuste || aliquotaIcmsOriginal.compareTo(aliquotaIcmsCalculada) >= 0) {
            return margOriginal;
        }
        BigDecimal fator1 = BigDecimal.ONE.add(margOriginal.divide(CEM, 10, RoundingMode.HALF_UP));
        BigDecimal fator2 = BigDecimal.ONE.subtract(aliquotaIcmsOriginal.divide(CEM, 10, RoundingMode.HALF_UP));
        BigDecimal fator3 = BigDecimal.ONE.subtract(aliquotaIcmsCalculada.divide(CEM, 10, RoundingMode.HALF_UP));
        BigDecimal resultado = fator1.multiply(fator2).divide(fator3, 10, RoundingMode.HALF_UP)
                .subtract(BigDecimal.ONE).multiply(CEM);
        return arredondamento.arredondarPadrao(resultado, 2);
    }
}
