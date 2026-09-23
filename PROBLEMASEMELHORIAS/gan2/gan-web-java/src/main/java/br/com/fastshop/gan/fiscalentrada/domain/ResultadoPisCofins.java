package br.com.fastshop.gan.fiscalentrada.domain;

import java.math.BigDecimal;

public record ResultadoPisCofins(
        String cstPis, BigDecimal aliquotaPis, String cstCofins, BigDecimal aliquotaCofins, String regra
) {
}
