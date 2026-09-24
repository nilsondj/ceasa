package br.com.fastshop.gan.parametros.domain;

/** Resultado de {@code DeterminacaoCobrancaFreteService#decidir}. */
public record ResultadoCobrancaFrete(boolean calcula, boolean isentoBndes, String mensagemAlerta) {

    public static ResultadoCobrancaFrete criarCalcula() {
        return new ResultadoCobrancaFrete(true, false, null);
    }

    public static ResultadoCobrancaFrete criarNaoCalcula() {
        return new ResultadoCobrancaFrete(false, false, null);
    }

    public static ResultadoCobrancaFrete criarIsentoBndes() {
        return new ResultadoCobrancaFrete(false, true, null);
    }

    public static ResultadoCobrancaFrete transportadoraCobraNaEntrega(String mensagem) {
        return new ResultadoCobrancaFrete(false, false, mensagem);
    }
}
