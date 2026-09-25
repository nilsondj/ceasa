package br.com.fastshop.gan.fiscalsaida.service;

import br.com.fastshop.gan.fiscalsaida.domain.ExcecaoPisCofins;
import br.com.fastshop.gan.fiscalsaida.domain.ResultadoAliquotaPisCofins;
import java.math.BigDecimal;
import org.springframework.stereotype.Service;

/**
 * Alíquotas de PIS/COFINS — equivalente a {@code aPIS}/{@code aConfins}/{@code aCofins}
 * (`ganlib1.prg:2944-3041`) e {@code CalculaPIS()} (`ganlib4.prg:38311-38397`). Ver
 * docs-claude/business-rules/02b-calculo-impostos-nfe.md, seção 6.1.
 *
 * <p>Alíquotas-padrão do regime não-cumulativo (Lucro Real) — a Fase 2 não encontrou lógica de
 * regime cumulativo (3%/0,65%) nem Simples Nacional no código de saída lido; consistente com o
 * CRT do emitente fixado em {@code "3"} (Regime Normal, ver seção 8.1 da Fase 2).
 */
@Service
public class AliquotaPisCofinsService {

    private static final BigDecimal ALIQUOTA_PIS_PADRAO = new BigDecimal("1.65");
    private static final BigDecimal ALIQUOTA_COFINS_PADRAO = new BigDecimal("7.6");

    /**
     * @param excecao  {@code null} quando o produto não está em {@code FPIS_EXC}/{@code PISCOFINS};
     *                 qualquer valor presente zera as duas alíquotas
     * @param linhaCarAudio  {@code MPROD == "CA00"} — mesma zeragem, regra à parte
     *                 (`ganlib1.prg:3013-3038`)
     */
    public ResultadoAliquotaPisCofins resolver(ExcecaoPisCofins excecao, boolean linhaCarAudio) {
        if (excecao != null || linhaCarAudio) {
            return new ResultadoAliquotaPisCofins(BigDecimal.ZERO, BigDecimal.ZERO);
        }
        return new ResultadoAliquotaPisCofins(ALIQUOTA_PIS_PADRAO, ALIQUOTA_COFINS_PADRAO);
    }
}
