package br.com.fastshop.gan.fiscalsaida.domain;

/**
 * {@code PISCOFINS->cTipoExcecao}, por NCM — zera a alíquota de PIS/COFINS. Ver
 * docs-claude/business-rules/02b-calculo-impostos-nfe.md, seção 6.1.
 */
public enum ExcecaoPisCofins {
    /** Tributação concentrada na indústria/importador. */
    MONOFASICO,
    /** Substituição Tributária de PIS/COFINS. */
    SUBSTITUICAO_TRIBUTARIA,
    /** Matéria-Prima do Bem — isenção específica (Lei do Bem/insumos de informática, INFERÊNCIA). */
    MATERIA_PRIMA_DO_BEM
}
