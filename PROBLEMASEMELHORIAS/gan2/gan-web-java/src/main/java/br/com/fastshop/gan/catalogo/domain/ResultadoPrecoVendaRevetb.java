package br.com.fastshop.gan.catalogo.domain;

import java.math.BigDecimal;

/**
 * Resultado de {@code CalculoPrecoVendaRevetbService#calcular} — os campos gravados em
 * {@code FTABPR} por {@code rtabela_rev()} (`revetb.prg:666-687`).
 *
 * @param preco1 {@code BPRECO1}/{@code BPRCAL} — preço final, base do cálculo dos demais
 * @param preco2 {@code BPRECO2} — {@code preco1 * 0,82 / 0,88}; semântica exata (modalidade de
 *               pagamento/canal) não confirmada pela Fase 2, ver Javadoc do serviço
 * @param preco3 {@code BPRECO3} — {@code preco1 * 0,82 / 0,93}; mesma ressalva de {@link #preco2}
 * @param juros  {@code BJUR} — {@code pptx} (taxa financeira do prazo de pagamento)
 * @param margem {@code BMARG} — {@code pptx + pp} (margem bruta total, juros inclusos)
 */
public record ResultadoPrecoVendaRevetb(BigDecimal preco1, BigDecimal preco2, BigDecimal preco3,
                                         BigDecimal juros, BigDecimal margem) {
}
