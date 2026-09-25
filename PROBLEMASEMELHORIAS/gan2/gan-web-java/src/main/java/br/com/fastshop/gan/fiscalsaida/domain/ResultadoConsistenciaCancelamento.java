package br.com.fastshop.gan.fiscalsaida.domain;

/**
 * Resultado de {@code ConsistenciaCancelamentoSaidaService#validar}. {@link #alertaNaoBloqueante}
 * é preenchido apenas quando {@link #podeCancelar} é {@code true} mas há um aviso a exibir (ex.
 * garantia complementar) — equivalente ao único caso não bloqueante da tabela do legado.
 */
public record ResultadoConsistenciaCancelamento(boolean podeCancelar, String mensagemBloqueio,
                                                  String alertaNaoBloqueante) {

    public static ResultadoConsistenciaCancelamento criarBloqueado(String mensagem) {
        return new ResultadoConsistenciaCancelamento(false, mensagem, null);
    }

    public static ResultadoConsistenciaCancelamento criarLiberado(String alertaNaoBloqueante) {
        return new ResultadoConsistenciaCancelamento(true, null, alertaNaoBloqueante);
    }
}
