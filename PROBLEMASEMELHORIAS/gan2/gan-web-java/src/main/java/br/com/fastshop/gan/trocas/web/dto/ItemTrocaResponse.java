package br.com.fastshop.gan.trocas.web.dto;

import br.com.fastshop.gan.trocas.domain.TrocaItem;
import java.math.BigDecimal;

public record ItemTrocaResponse(
        Long id,
        String codigoProdutoOriginal,
        BigDecimal valorUnitarioOriginal,
        BigDecimal quantidade
) {
    public static ItemTrocaResponse de(TrocaItem item) {
        return new ItemTrocaResponse(item.getId(), item.getCodigoProdutoOriginal(),
                item.getValorUnitarioOriginal(), item.getQuantidade());
    }
}
