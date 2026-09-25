package br.com.fastshop.gan.fiscalentrada.domain;

/**
 * As duas tabelas de item possíveis para uma nota de entrada — nunca ambas no mesmo documento. Ver
 * docs-claude/business-rules/09a-notas-fiscais-entrada.md, seção 4.
 */
public enum TipoRegistroEntrada {
    /** Movimenta estoque físico. */
    ERECOMP,
    /** Só livro fiscal (escrituração) — não movimenta estoque. */
    EREMAT_CP
}
