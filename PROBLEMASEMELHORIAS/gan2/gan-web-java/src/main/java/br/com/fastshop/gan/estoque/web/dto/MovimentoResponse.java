package br.com.fastshop.gan.estoque.web.dto;

import br.com.fastshop.gan.estoque.domain.MovimentoEstoque;
import br.com.fastshop.gan.estoque.domain.TipoMovimento;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record MovimentoResponse(
        Long id,
        TipoMovimento tipo,
        BigDecimal quantidade,
        BigDecimal custoUnitario,
        LocalDateTime dataMovimento,
        String documentoReferencia
) {
    public static MovimentoResponse de(MovimentoEstoque movimento) {
        return new MovimentoResponse(movimento.getId(), movimento.getTipo(), movimento.getQuantidade(),
                movimento.getCustoUnitario(), movimento.getDataMovimento(), movimento.getDocumentoReferencia());
    }
}
