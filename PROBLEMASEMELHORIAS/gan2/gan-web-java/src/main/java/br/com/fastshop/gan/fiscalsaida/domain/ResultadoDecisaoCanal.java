package br.com.fastshop.gan.fiscalsaida.domain;

/**
 * Resultado de {@code DecisaoCanalEmissaoService#decidir}. Ver
 * docs-claude/business-rules/02a-emissao-nfe-venda.md.
 */
public record ResultadoDecisaoCanal(CanalEmissaoFiscal canal, String motivoNfeCompletaForcada) {

    public static ResultadoDecisaoCanal criarCupom(CanalEmissaoFiscal canal) {
        return new ResultadoDecisaoCanal(canal, null);
    }

    public static ResultadoDecisaoCanal criarNfeCompleta(String motivo) {
        return new ResultadoDecisaoCanal(CanalEmissaoFiscal.NFE_COMPLETA, motivo);
    }
}
