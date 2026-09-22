package br.com.fastshop.gan.catalogo.domain;

import java.math.BigDecimal;

/** Resultado agregado de {@code CustoConjuntoService#calcularCustoConjunto}. */
public record CustoConjuntoResultado(
        BigDecimal custoPresente,
        BigDecimal custoAvp,
        BigDecimal custoComJuros
) {
}
