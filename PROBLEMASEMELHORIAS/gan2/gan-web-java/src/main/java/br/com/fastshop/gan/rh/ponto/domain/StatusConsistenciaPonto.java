package br.com.fastshop.gan.rh.ponto.domain;

/** Resultado de {@code TAC_PontoOK}. Ver {@code ConsistenciaPontoService}. */
public enum StatusConsistenciaPonto {
    /** Jornada consistente e dentro do limite — segue liberado. */
    OK,
    /** Excesso de jornada dentro da janela de tolerância — o próprio funcionário pode se autoliberar. */
    REQUER_AUTOLIBERACAO,
    /** Bloqueado — mensagem explica o motivo. */
    BLOQUEADO
}
