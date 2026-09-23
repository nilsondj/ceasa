package br.com.fastshop.gan.assistenciatecnica.web.dto;

import br.com.fastshop.gan.assistenciatecnica.domain.EventoFicha;
import br.com.fastshop.gan.assistenciatecnica.domain.LogFicha;
import br.com.fastshop.gan.assistenciatecnica.domain.StatusFicha;
import java.time.LocalDateTime;

public record LogFichaResponse(
        int sequencia,
        EventoFicha evento,
        StatusFicha status,
        String observacao,
        LocalDateTime dataInicio,
        LocalDateTime dataFim,
        String usuario
) {
    public static LogFichaResponse de(LogFicha log) {
        return new LogFichaResponse(log.getSequencia(), log.getEvento(), log.getStatus(), log.getObservacao(),
                log.getDataInicio(), log.getDataFim(), log.getUsuario());
    }
}
