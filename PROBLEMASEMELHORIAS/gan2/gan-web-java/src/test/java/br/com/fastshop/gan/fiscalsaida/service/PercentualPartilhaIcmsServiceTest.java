package br.com.fastshop.gan.fiscalsaida.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Valida o calendário de transição da partilha do ICMS (EC 87/2015). */
class PercentualPartilhaIcmsServiceTest {

    private final PercentualPartilhaIcmsService service = new PercentualPartilhaIcmsService();

    @Test
    void ate2016QuarentaPorCento() {
        assertThat(service.percentualUfDestino(2015)).isEqualByComparingTo("40");
        assertThat(service.percentualUfDestino(2016)).isEqualByComparingTo("40");
    }

    @Test
    void em2017SessentaPorCento() {
        assertThat(service.percentualUfDestino(2017)).isEqualByComparingTo("60");
    }

    @Test
    void em2018OitentaPorCento() {
        assertThat(service.percentualUfDestino(2018)).isEqualByComparingTo("80");
    }

    @Test
    void desde2019CemPorCento() {
        assertThat(service.percentualUfDestino(2019)).isEqualByComparingTo("100");
        assertThat(service.percentualUfDestino(2026)).isEqualByComparingTo("100");
    }

    @Test
    void partilhaIntegralParaDestinoSoDesde2019() {
        assertThat(service.partilhaIntegralParaDestino(2018)).isFalse();
        assertThat(service.partilhaIntegralParaDestino(2019)).isTrue();
    }
}
