package br.com.fastshop.gan.fiscalsaida.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/** Valida {@code EhServCortesia()}: bloqueio de emissão para Suporte Digital de valor simbólico. */
class EhServCortesiaServiceTest {

    private final EhServCortesiaService service = new EhServCortesiaService();

    @Test
    void suporteDigitalDentroDoLimiteEhCortesia() {
        boolean resultado = service.ehCortesia(true, new BigDecimal("0.01"), new BigDecimal("0.01"));

        assertThat(resultado).isTrue();
    }

    @Test
    void suporteDigitalAcimaDoLimiteNaoEhCortesia() {
        boolean resultado = service.ehCortesia(true, new BigDecimal("50"), new BigDecimal("0.01"));

        assertThat(resultado).isFalse();
    }

    @Test
    void foraDaReguaDeSuporteDigitalNuncaEhCortesia() {
        boolean resultado = service.ehCortesia(false, BigDecimal.ZERO, new BigDecimal("0.01"));

        assertThat(resultado).isFalse();
    }
}
