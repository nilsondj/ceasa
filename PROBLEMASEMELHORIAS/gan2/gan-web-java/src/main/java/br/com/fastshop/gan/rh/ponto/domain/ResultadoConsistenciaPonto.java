package br.com.fastshop.gan.rh.ponto.domain;

/**
 * Resultado de {@link br.com.fastshop.gan.rh.ponto.service.ConsistenciaPontoService#verificar}.
 * {@code minutosExcedente} só é relevante para {@link StatusConsistenciaPonto#REQUER_AUTOLIBERACAO}.
 */
public record ResultadoConsistenciaPonto(StatusConsistenciaPonto status, String mensagem, int minutosExcedente) {

    public static ResultadoConsistenciaPonto ok() {
        return new ResultadoConsistenciaPonto(StatusConsistenciaPonto.OK, null, 0);
    }

    public static ResultadoConsistenciaPonto bloqueado(String mensagem) {
        return new ResultadoConsistenciaPonto(StatusConsistenciaPonto.BLOQUEADO, mensagem, 0);
    }

    public static ResultadoConsistenciaPonto requerAutoliberacao(String mensagem, int minutosExcedente) {
        return new ResultadoConsistenciaPonto(StatusConsistenciaPonto.REQUER_AUTOLIBERACAO, mensagem, minutosExcedente);
    }
}
