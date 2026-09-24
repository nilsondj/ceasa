package br.com.fastshop.gan.parametros.celular.domain;

/**
 * {@code TIPO_PLANO} no arquivo de importação de planos, gravado em {@code FCADCEL->EPREPOS}. Ver
 * docs-claude/business-rules/08b-tabela-preco-celular.md, seção "Opção 1 — Imp_Planos()".
 */
public enum TipoPlanoCelular {
    /** {@code "R"}. */
    PRE_PAGO,
    /** {@code "O"}. */
    POS_PAGO
}
