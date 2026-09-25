package br.com.fastshop.gan.fiscalentrada.domain;

/**
 * Status calculado (não persistido) de uma posição de {@code ECREBPOS} — equivalente a
 * {@code ret_stsreb()} (`ganlib2.prg:32362-32409`). Ver
 * docs-claude/business-rules/09b-custo-reposicao-rebate.md, seção 5.1.
 */
public enum StatusRebatePosicao {
    ABERTO,
    /** ND emitida — checado ANTES de {@link #CANCELADO} no legado; ver Javadoc de
     *  {@code StatusRebatePosicaoService} para o achado de UX associado. */
    ND_EMITIDA,
    CANCELADO,
    FINALIZADO,
    RETROATIVO,
    INDEFINIDO
}
