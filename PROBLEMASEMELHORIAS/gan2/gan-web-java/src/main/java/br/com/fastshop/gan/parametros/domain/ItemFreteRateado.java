package br.com.fastshop.gan.parametros.domain;

import java.math.BigDecimal;

/** Resultado de {@code RateioFreteService#ratear} para uma nota fiscal. */
public record ItemFreteRateado(String chaveNotaFiscal, BigDecimal valorRateado) {
}
