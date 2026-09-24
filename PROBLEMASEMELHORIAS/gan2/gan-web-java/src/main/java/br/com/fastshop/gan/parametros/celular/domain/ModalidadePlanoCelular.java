package br.com.fastshop.gan.parametros.celular.domain;

/**
 * {@code MODALIDADE} — domínio {@code "1"}-{@code "6"} compartilhado por {@code FCADCEL} e
 * {@code FTABCEL}. Ver docs-claude/business-rules/08b-tabela-preco-celular.md, seção "Opção 1 —
 * Imp_Planos()".
 */
public enum ModalidadePlanoCelular {
    NOVO_PLANO,
    PORTABILIDADE,
    TROCA,
    ADICIONAL_PORTABILIDADE,
    ADICIONAL_TROCA,
    ADICIONAL_NOVO_PLANO
}
