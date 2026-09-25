package br.com.fastshop.gan.fiscalsaida.domain;

import java.math.BigDecimal;

/** Resultado de {@code AliquotaPisCofinsService#resolver}. */
public record ResultadoAliquotaPisCofins(BigDecimal aliquotaPis, BigDecimal aliquotaCofins) {
}
