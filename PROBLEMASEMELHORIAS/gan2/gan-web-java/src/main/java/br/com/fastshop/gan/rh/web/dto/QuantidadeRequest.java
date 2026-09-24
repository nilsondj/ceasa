package br.com.fastshop.gan.rh.web.dto;

import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record QuantidadeRequest(@NotNull BigDecimal quantidade) {
}
