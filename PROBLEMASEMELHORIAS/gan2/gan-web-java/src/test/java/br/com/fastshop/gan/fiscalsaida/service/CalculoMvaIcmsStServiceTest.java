package br.com.fastshop.gan.fiscalsaida.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Valida o cálculo de MVA/MVA ajustada de ICMS-ST. */
class CalculoMvaIcmsStServiceTest {

    private CalculoMvaIcmsStService service;

    @BeforeEach
    void setUp() {
        service = new CalculoMvaIcmsStService(new ArredondamentoFiscalService());
    }

    @Test
    void operacaoInternaSemAjusteMantemMvaCadastrada() {
        BigDecimal resultado = service.calcularOperacaoInterna(new BigDecimal("40"), false,
                new BigDecimal("12"), new BigDecimal("18"));

        assertThat(resultado).isEqualByComparingTo("40");
    }

    @Test
    void operacaoInternaComAjusteRegionalRecalcula() {
        BigDecimal resultado = service.calcularOperacaoInterna(new BigDecimal("40"), true,
                new BigDecimal("12"), new BigDecimal("18"));

        assertThat(resultado).isEqualByComparingTo("50.24");
    }

    @Test
    void interestadualComAliquotaOriginalMenorRecalculaMvaAjustada() {
        BigDecimal resultado = service.calcularAjustadaInterestadual(new BigDecimal("40"),
                new BigDecimal("12"), new BigDecimal("18"), false);

        assertThat(resultado).isEqualByComparingTo("50.24");
    }

    @Test
    void interestadualComAliquotaOriginalMaiorOuIgualMantemMvaOriginal() {
        BigDecimal resultado = service.calcularAjustadaInterestadual(new BigDecimal("40"),
                new BigDecimal("18"), new BigDecimal("18"), false);

        assertThat(resultado).isEqualByComparingTo("40");
    }

    @Test
    void excecaoRegra6ForcaMvaOriginalMesmoComAliquotaMenor() {
        BigDecimal resultado = service.calcularAjustadaInterestadual(new BigDecimal("40"),
                new BigDecimal("12"), new BigDecimal("18"), true);

        assertThat(resultado).isEqualByComparingTo("40");
    }
}
