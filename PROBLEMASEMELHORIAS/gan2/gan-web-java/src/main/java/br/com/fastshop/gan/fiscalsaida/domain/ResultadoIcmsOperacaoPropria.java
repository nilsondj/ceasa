package br.com.fastshop.gan.fiscalsaida.domain;

import java.math.BigDecimal;

/**
 * Resultado de {@code CalculoIcmsOperacaoPropriaService#calcular} — equivalente às variáveis
 * {@code nBaseIcm}/{@code nValorICMS}/{@code nBaseIcmFrete}/{@code nValorICMS_Frete}
 * (`ganlib1.prg:60036-60138`). Ver docs-claude/business-rules/02b-calculo-impostos-nfe.md, seção 2.3.
 */
public record ResultadoIcmsOperacaoPropria(BigDecimal baseIcms, BigDecimal valorIcms,
                                            BigDecimal baseIcmsFrete, BigDecimal valorIcmsFrete) {
}
