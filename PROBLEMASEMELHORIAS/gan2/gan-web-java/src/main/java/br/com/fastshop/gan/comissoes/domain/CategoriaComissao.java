package br.com.fastshop.gan.comissoes.domain;

/**
 * Categoria de item para fins de percentual de Comissão Mista — equivalente ao {@code cPAICS}
 * (`Id_BPAICS(SKU)` ∈ {@code {A,P,S,I}}) usado em {@code ComissaoMista_PercComissao}
 * (`lib_m1.prg:13613-13656`). Ver docs-claude/business-rules/05b-comissao-regua-extrato.md,
 * seção "Comissão Mista".
 */
public enum CategoriaComissao {
    ACESSORIO,
    PRODUTO,
    SERVICO,
    HABILITACAO
}
