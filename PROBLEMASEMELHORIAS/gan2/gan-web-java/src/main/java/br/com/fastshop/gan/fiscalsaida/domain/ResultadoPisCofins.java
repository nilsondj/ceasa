package br.com.fastshop.gan.fiscalsaida.domain;

import java.math.BigDecimal;

/** Resultado de {@code BaseCalculoPisCofinsService#calcular}. */
public record ResultadoPisCofins(BigDecimal basePis, BigDecimal valorPis, BigDecimal baseCofins,
                                  BigDecimal valorCofins) {
}
