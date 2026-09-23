package br.com.fastshop.gan.parametros.web.dto;

import br.com.fastshop.gan.parametros.domain.ParametroFilial;

public record ParametroFilialResponse(
        Long id,
        Integer empresa,
        String filial,
        long pnf,
        long pnfE,
        long pnfB,
        long pdocint,
        long pnfce,
        String pserie,
        String pserienfe
) {
    public static ParametroFilialResponse de(ParametroFilial parametro) {
        return new ParametroFilialResponse(parametro.getId(), parametro.getEmpresa(), parametro.getFilial(),
                parametro.getPnf(), parametro.getPnfE(), parametro.getPnfB(), parametro.getPdocint(),
                parametro.getPnfce(), parametro.getPserie(), parametro.getPserienfe());
    }
}
