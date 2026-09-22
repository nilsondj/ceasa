package br.com.fastshop.gan.trocas.web.dto;

import br.com.fastshop.gan.trocas.domain.OrdemColeta;
import java.time.LocalDateTime;

public record OrdemColetaResponse(
        Long id,
        Long trocaId,
        String cliente,
        String enderecoColeta,
        String transportadora,
        boolean frotaPropria,
        LocalDateTime dataGeracao,
        boolean cancelada
) {
    public static OrdemColetaResponse de(OrdemColeta ordem) {
        return new OrdemColetaResponse(ordem.getId(), ordem.getTroca().getId(), ordem.getCliente(),
                ordem.getEnderecoColeta(), ordem.getTransportadora(), ordem.isFrotaPropria(),
                ordem.getDataGeracao(), ordem.isCancelada());
    }
}
