package br.com.fastshop.gan.fiscalentrada.domain;

/**
 * Os campos gravados em {@code FRSAID} (não em {@code ERENT}) logo após a emissão de uma NF de
 * devolução de venda — equivalente a `gan_1.prg:18358-18362`. Ver
 * docs-claude/business-rules/09a-notas-fiscais-entrada.md, seção 3.2.
 *
 * @param snfentr   {@code SNFENTR} — número da NF de entrada (devolução) recém-gerada
 * @param sserieDv  {@code SSERIE_DV} — série da NF de entrada
 * @param smovst    {@code SMOVST} — sempre {@code false} após a devolução
 */
public record AtualizacaoVinculoDevolucao(long snfentr, String sserieDv, boolean smovst) {
}
