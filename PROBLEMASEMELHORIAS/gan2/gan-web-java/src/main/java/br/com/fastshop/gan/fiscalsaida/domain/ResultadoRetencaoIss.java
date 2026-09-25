package br.com.fastshop.gan.fiscalsaida.domain;

import java.math.BigDecimal;

/**
 * Resultado de {@code RetencaoIssService#aplicar} — equivalente aos campos
 * {@code FNFSERV->FISSRET}/{@code FALIQISSRT}/{@code FISS}/{@code FVRISS} após a decisão de
 * retenção (`ganlib2.prg:53979-53984,54095-54100`).
 */
public record ResultadoRetencaoIss(boolean retido, BigDecimal aliquotaRetida, BigDecimal valorIssRetido) {

    public static ResultadoRetencaoIss criarSemRetencao() {
        return new ResultadoRetencaoIss(false, null, null);
    }

    public static ResultadoRetencaoIss criarComRetencao(BigDecimal aliquota, BigDecimal valorRetido) {
        return new ResultadoRetencaoIss(true, aliquota, valorRetido);
    }
}
