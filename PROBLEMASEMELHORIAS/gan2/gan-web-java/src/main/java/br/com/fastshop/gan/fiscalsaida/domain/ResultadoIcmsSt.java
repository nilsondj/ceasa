package br.com.fastshop.gan.fiscalsaida.domain;

import java.math.BigDecimal;

/**
 * Resultado de {@code CalculoIcmsStService#calcular} — equivalente às variáveis de retorno de
 * {@code calc_item_icmsst()} (`ganlib4.prg:53691-54005`). Ver
 * docs-claude/business-rules/02b-calculo-impostos-nfe.md, seção 3.3.
 */
public record ResultadoIcmsSt(BigDecimal baseCalculoIcmsSt, BigDecimal valorIcmsSt, BigDecimal valorIcmsNormal) {
}
