package br.com.fastshop.gan.trocas.domain;

/**
 * Corresponde a {@code FTROCAS.RTIP} no legado — ver
 * docs-claude/business-rules/04a-nucleo-fluxo-trocas.md ("Tipos de ficha (RTIP) e subtipos").
 */
public enum TipoFicha {
    TROCA,
    CANCELAMENTO,
    DEVOLUCAO
}
