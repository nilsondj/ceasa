package br.com.fastshop.gan.fiscalentrada.domain;

/**
 * Entrada da determinação de PIS/COFINS na entrada — equivalente aos parâmetros de
 * {@code RetCST_PIS_COFINS_Entradas()} (`ganlib3.prg:49891`). Ver {@code PisCofinsEntradaService}.
 *
 * @param cfop                 CFOP da operação (nunca tem fallback curinga)
 * @param linhaProduto         linha do produto
 * @param codigoProduto        código do produto
 * @param tipoMovimento        tipo de movimento interno (ex. {@code "RR"} devolução)
 * @param suframa              produto com incentivo Suframa (nunca tem fallback curinga)
 * @param materiaPrimaOuBemComReducaoBaseNegativa equivalente a {@code lMPBem} — reduz direto para
 *                             CST 98/alíquota 0 sem consultar a tabela
 * @param notaOrigemBonificacao equivalente a {@code lNFRU} — devolução cuja NF de origem é do
 *                             tipo bonificação; mesma saída direta que {@code lMPBem}
 * @param devolucaoEmFilialBlocoK {@code true} quando {@code tipoMovimento} é devolução
 *                             ({@code "RR"}/{@code "DV"}) e a filial está na régua
 *                             {@code _FIL_BLOCO_K} — dispara a reclassificação de CST da seção 3.3
 */
public record ContextoPisCofinsEntrada(
        String cfop,
        String linhaProduto,
        String codigoProduto,
        String tipoMovimento,
        boolean suframa,
        boolean materiaPrimaOuBemComReducaoBaseNegativa,
        boolean notaOrigemBonificacao,
        boolean devolucaoEmFilialBlocoK
) {
}
