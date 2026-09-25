package br.com.fastshop.gan.fiscalentrada.domain;

/**
 * {@code ECREBATE->BFORM} — como o valor do rebate é efetivamente recebido/compensado. Ver
 * docs-claude/business-rules/09b-custo-reposicao-rebate.md, seção 6.
 */
public enum FormaAplicacaoRebate {
    /** {@code "D"} — Depósito Bancário. */
    DEPOSITO,
    /** {@code "A"} — Aplicável na duplicata (abate diretamente título(s) do fornecedor). */
    APLICAVEL_DUPLICATA,
    /** {@code "P"} — Produto no pedido. */
    PRODUTO_PEDIDO,
    /** {@code "N"} — NF de Serviço (gera Nota Fiscal de Serviço adicional quando exigido). */
    NF_SERVICO
}
