package br.com.fastshop.gan.parametros.precotabela.domain;

/**
 * Resultado de {@code RecalculoPrecoService#recalcular} — equivalente ao item 10 da seção
 * "rtabelaE": se {@code BPRECO1} fica negativo ao final do cálculo, o registro é apagado, não
 * persistido com preço inválido. Ver docs-claude/business-rules/08b-tabela-preco-celular.md.
 */
public record ResultadoRecalculoPreco(boolean deveSerExcluido, String motivoExclusao) {

    public static ResultadoRecalculoPreco criarValido() {
        return new ResultadoRecalculoPreco(false, null);
    }

    public static ResultadoRecalculoPreco criarParaExcluir(String motivo) {
        return new ResultadoRecalculoPreco(true, motivo);
    }
}
