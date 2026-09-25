package br.com.fastshop.gan.fiscalentrada.domain;

/**
 * Resultado de {@code ConsistenciaCancelamentoEntradaService#validar} — mesmo formato de
 * {@code ResultadoConsistenciaCancelamento} do módulo Fiscal Saída (bloqueio com mensagem
 * literal, ou liberação), replicado aqui para manter os módulos independentes.
 */
public record ResultadoConsistenciaCancelamentoEntrada(boolean podeCancelar, String mensagemBloqueio) {

    public static ResultadoConsistenciaCancelamentoEntrada criarBloqueado(String mensagem) {
        return new ResultadoConsistenciaCancelamentoEntrada(false, mensagem);
    }

    public static ResultadoConsistenciaCancelamentoEntrada criarLiberado() {
        return new ResultadoConsistenciaCancelamentoEntrada(true, null);
    }
}
