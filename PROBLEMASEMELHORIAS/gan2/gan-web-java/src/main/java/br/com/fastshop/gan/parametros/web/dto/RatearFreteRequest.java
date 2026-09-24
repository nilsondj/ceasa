package br.com.fastshop.gan.parametros.web.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.List;

public record RatearFreteRequest(@NotNull BigDecimal valorTotalFatura, @NotEmpty List<ItemRateioFreteRequest> itens,
                                  boolean tituloJaGerado) {
}
