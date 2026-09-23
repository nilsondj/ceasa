package br.com.fastshop.gan.assistenciatecnica.web.dto;

import br.com.fastshop.gan.assistenciatecnica.domain.FichaTecnica;
import br.com.fastshop.gan.assistenciatecnica.domain.StatusFicha;

public record FichaTecnicaResponse(
        Long id,
        Integer empresa,
        String filial,
        String codigoProduto,
        String numeroSerie,
        StatusFicha statusFicha,
        int classificacaoTriagem,
        boolean triada,
        boolean retriada,
        boolean arquivada
) {
    public static FichaTecnicaResponse de(FichaTecnica ficha) {
        return new FichaTecnicaResponse(ficha.getId(), ficha.getEmpresa(), ficha.getFilial(),
                ficha.getCodigoProduto(), ficha.getNumeroSerie(), ficha.getStatusFicha(),
                ficha.getClassificacaoTriagem(), ficha.isTriada(), ficha.isRetriada(), ficha.isArquivada());
    }
}
