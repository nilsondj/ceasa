package br.com.fastshop.gan.listacasamento.homologacao.domain;

/**
 * As quatro aprovações da Ficha de Homologação de Produto — ver
 * docs-claude/business-rules/11c-ficha-homologacao-codigo-barras.md, seção 1.2.
 */
public enum TipoAprovacaoFicha {
    /** {@code HAP_C} (+ {@code HAP_V}). */
    COMERCIAL,
    /** {@code HAP_CAD}. */
    CADASTRO,
    /** {@code HAP_F}. */
    FINANCEIRA,
    /** {@code HAP_CON} — só obrigatória quando o produto é elegível ao incentivo "MP do Bem". */
    CONTABIL
}
