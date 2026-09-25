package br.com.fastshop.gan.fiscalsaida.domain;

import java.math.BigDecimal;

/**
 * Resultado de {@code CalculoDifalPartilhaService#calcular} — equivalente às variáveis de retorno
 * de {@code CalcICMSPartilha()} (`ganlib6.prg:8591-8722`). Ver
 * docs-claude/business-rules/02b-calculo-impostos-nfe.md, seção 4.2.
 */
public record ResultadoDifalPartilha(BigDecimal valorDifal, BigDecimal valorIcmsUfDestino,
                                      BigDecimal valorIcmsUfRemetente, BigDecimal valorFcpUfDestino) {
}
