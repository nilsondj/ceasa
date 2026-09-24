package br.com.fastshop.gan.fiscalentrada.web.dto;

import br.com.fastshop.gan.fiscalentrada.domain.VesTerceiro;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record MovimentoTerceiroRequest(@NotNull BigDecimal quantidade, @NotNull BigDecimal valor,
                                        @NotNull VesTerceiro ves) {
}
