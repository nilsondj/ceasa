package br.com.fastshop.gan.parametros.domain;

/**
 * Contexto para {@code DeterminacaoCobrancaFreteService} — equivalente às condições checadas por
 * {@code VrfFrete()}. Ver docs-claude/business-rules/08c-frete-agendamento-entrega.md, seção 1.4.
 */
public record ContextoCobrancaFrete(CodigoFrete codigoFrete, boolean retirada, boolean campoRetiradaPreenchido,
                                     boolean condicaoPagamentoBndes, boolean filialComEquipamentoFiscal) {
}
