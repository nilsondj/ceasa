package br.com.fastshop.gan.financeiro.domain;

/**
 * Máquina de estados de um crédito de devolução — equivalente a {@code RetStatusCred}
 * (`ganlib3.prg:48807-48928`). Calculada dinamicamente a partir de {@link TituloReceber#isBaixado()}
 * e da existência de um {@link LiberacaoCredito} para a mesma chave, nunca persistida como campo.
 * Ver docs-claude/business-rules/07a-contas-receber-liberacao-credito.md.
 */
public enum StatusCredito {
    /** {@code RBAIX = .F.} e não existe {@link LiberacaoCredito} — estado inicial. */
    A_LIBERAR,
    /** {@code RBAIX = .F.} e existe {@link LiberacaoCredito} — autorizado, ainda não consumido. */
    LIBERADO,
    /** {@code RBAIX = .T.} — já utilizado. */
    BAIXADO
}
