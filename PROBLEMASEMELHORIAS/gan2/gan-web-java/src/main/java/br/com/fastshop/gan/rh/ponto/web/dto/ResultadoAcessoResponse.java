package br.com.fastshop.gan.rh.ponto.web.dto;

import br.com.fastshop.gan.rh.ponto.domain.ResultadoAcessoTac;
import br.com.fastshop.gan.rh.ponto.domain.StatusConsistenciaPonto;

public record ResultadoAcessoResponse(boolean liberado, String mensagemBloqueio, StatusConsistenciaPonto status,
                                       Integer minutosExcedente) {

    public static ResultadoAcessoResponse de(ResultadoAcessoTac resultado) {
        if (resultado.consistencia() == null) {
            return new ResultadoAcessoResponse(resultado.liberado(), resultado.mensagemBloqueio(), null, null);
        }
        return new ResultadoAcessoResponse(resultado.liberado(), resultado.mensagemBloqueio(),
                resultado.consistencia().status(), resultado.consistencia().minutosExcedente());
    }
}
