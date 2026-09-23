package br.com.fastshop.gan.financeiro.web.dto;

import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record EstornoPixRequest(@NotNull BigDecimal valorEstornado) {
}
