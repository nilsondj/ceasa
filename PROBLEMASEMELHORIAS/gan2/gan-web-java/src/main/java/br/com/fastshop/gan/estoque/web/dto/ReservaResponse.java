package br.com.fastshop.gan.estoque.web.dto;

import br.com.fastshop.gan.estoque.domain.ReservaEstoque;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record ReservaResponse(
        Long id,
        BigDecimal quantidade,
        String referenciaPedido,
        LocalDateTime dataCriacao,
        LocalDateTime dataExpiracao,
        boolean liberada
) {
    public static ReservaResponse de(ReservaEstoque reserva) {
        return new ReservaResponse(reserva.getId(), reserva.getQuantidade(), reserva.getReferenciaPedido(),
                reserva.getDataCriacao(), reserva.getDataExpiracao(), reserva.isLiberada());
    }
}
