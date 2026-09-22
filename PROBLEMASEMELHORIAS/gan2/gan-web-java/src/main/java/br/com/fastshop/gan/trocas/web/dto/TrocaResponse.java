package br.com.fastshop.gan.trocas.web.dto;

import br.com.fastshop.gan.trocas.domain.StatusFicha;
import br.com.fastshop.gan.trocas.domain.SubtipoTroca;
import br.com.fastshop.gan.trocas.domain.TipoFicha;
import br.com.fastshop.gan.trocas.domain.Troca;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record TrocaResponse(
        Long id,
        TipoFicha tipo,
        SubtipoTroca subtipo,
        StatusFicha status,
        String motivoBloqueio,
        String nfOrigemNumero,
        String nfOrigemSerie,
        String nfOrigemFilial,
        BigDecimal valorCredito,
        String aprovadoPor,
        LocalDateTime dataAprovacao,
        boolean processoFinalizado,
        LocalDateTime dataAbertura
) {
    public static TrocaResponse de(Troca troca) {
        return new TrocaResponse(troca.getId(), troca.getTipo(), troca.getSubtipo(), troca.getStatus(),
                troca.getMotivoBloqueio(), troca.getNfOrigemNumero(), troca.getNfOrigemSerie(),
                troca.getNfOrigemFilial(), troca.getValorCredito(), troca.getAprovadoPor(),
                troca.getDataAprovacao(), troca.isProcessoFinalizado(), troca.getDataAbertura());
    }
}
