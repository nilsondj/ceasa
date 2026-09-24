package br.com.fastshop.gan.parametros.web.dto;

import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record ReconciliarTotaisFaturaRequest(int quantidadeGravada, int quantidadeRecalculada,
                                              @NotNull BigDecimal valorGravado, @NotNull BigDecimal valorRecalculado) {
}
