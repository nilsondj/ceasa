package br.com.fastshop.gan.rh.ponto.domain;

/** Resultado de {@link br.com.fastshop.gan.rh.ponto.service.AcessoTacService#verificarAcesso}. */
public record ResultadoAcessoTac(boolean liberado, String mensagemBloqueio, ResultadoConsistenciaPonto consistencia) {

    public static ResultadoAcessoTac criarLiberado() {
        return new ResultadoAcessoTac(true, null, ResultadoConsistenciaPonto.ok());
    }

    public static ResultadoAcessoTac criarBloqueado(String mensagem) {
        return new ResultadoAcessoTac(false, mensagem, null);
    }

    public static ResultadoAcessoTac deConsistencia(ResultadoConsistenciaPonto consistencia) {
        boolean bloqueado = consistencia.status() == StatusConsistenciaPonto.BLOQUEADO;
        return new ResultadoAcessoTac(!bloqueado, bloqueado ? consistencia.mensagem() : null, consistencia);
    }
}
