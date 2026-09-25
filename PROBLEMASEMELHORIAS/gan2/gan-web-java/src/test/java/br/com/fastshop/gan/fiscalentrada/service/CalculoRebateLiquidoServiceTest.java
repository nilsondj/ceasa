package br.com.fastshop.gan.fiscalentrada.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/** Valida dgVbUnRe() (gan_23f.prg:73094-73112). */
class CalculoRebateLiquidoServiceTest {

    private final CalculoRebateLiquidoService service = new CalculoRebateLiquidoService();

    @Test
    void deflacionaValorBrutoPelaAliquotaCombinada() {
        BigDecimal resultado = service.calcularValorLiquido(new BigDecimal("100"), new BigDecimal("10"));

        assertThat(resultado).isEqualByComparingTo("90");
    }

    @Test
    void aliquotaZeroMantemValorBrutoIntacto() {
        BigDecimal resultado = service.calcularValorLiquido(new BigDecimal("50"), BigDecimal.ZERO);

        assertThat(resultado).isEqualByComparingTo("50");
    }
}
