package br.com.fastshop.gan.fiscalsaida.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.fiscalsaida.domain.ResultadoDifalPartilha;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Valida {@code CalcICMSPartilha()}: DIFAL, partilha por calendário EC 87/2015 e FCP de destino. */
class CalculoDifalPartilhaServiceTest {

    private CalculoDifalPartilhaService service;

    @BeforeEach
    void setUp() {
        service = new CalculoDifalPartilhaService(new ArredondamentoFiscalService(), new PercentualPartilhaIcmsService());
    }

    @Test
    void desde2019CemPorCentoVaiParaUfDestinoENadaParaRemetente() {
        ResultadoDifalPartilha resultado = service.calcular(new BigDecimal("1000"), BigDecimal.ZERO,
                new BigDecimal("18"), new BigDecimal("12"), BigDecimal.ONE, BigDecimal.ONE,
                new BigDecimal("2"), "SP", 2020, false, false, false);

        assertThat(resultado.valorDifal()).isEqualByComparingTo("60.00");
        assertThat(resultado.valorIcmsUfDestino()).isEqualByComparingTo("60.00");
        assertThat(resultado.valorIcmsUfRemetente()).isEqualByComparingTo("0");
        assertThat(resultado.valorFcpUfDestino()).isEqualByComparingTo("20.00");
    }

    @Test
    void antesDe2019DivideEntreDestinoERemetenteConformeCalendario() {
        ResultadoDifalPartilha resultado = service.calcular(new BigDecimal("1000"), BigDecimal.ZERO,
                new BigDecimal("18"), new BigDecimal("12"), BigDecimal.ONE, BigDecimal.ONE,
                BigDecimal.ZERO, "SP", 2016, false, false, false);

        // difal=60, percPartilha 2016=40% -> destino=24.00, remetente=60-24=36.00
        assertThat(resultado.valorIcmsUfDestino()).isEqualByComparingTo("24.00");
        assertThat(resultado.valorIcmsUfRemetente()).isEqualByComparingTo("36.00");
    }

    @Test
    void difalNuncaFicaNegativo() {
        ResultadoDifalPartilha resultado = service.calcular(new BigDecimal("1000"), BigDecimal.ZERO,
                new BigDecimal("10"), new BigDecimal("18"), BigDecimal.ONE, BigDecimal.ONE,
                BigDecimal.ZERO, "SP", 2020, false, false, false);

        assertThat(resultado.valorDifal()).isEqualByComparingTo("0");
        assertThat(resultado.valorIcmsUfDestino()).isEqualByComparingTo("0");
    }

    @Test
    void ajusteBahiaCalculaFcpMesmoComBaseZerada() {
        ResultadoDifalPartilha resultado = service.calcular(new BigDecimal("1000"), BigDecimal.ZERO,
                new BigDecimal("18"), new BigDecimal("12"), BigDecimal.ZERO, BigDecimal.ONE,
                new BigDecimal("2"), "BA", 2020, false, false, false);

        assertThat(resultado.valorFcpUfDestino()).isEqualByComparingTo("20.00");
    }

    @Test
    void produtoImuneZeraTudo() {
        ResultadoDifalPartilha resultado = service.calcular(new BigDecimal("1000"), BigDecimal.ZERO,
                new BigDecimal("18"), new BigDecimal("12"), BigDecimal.ONE, BigDecimal.ONE,
                new BigDecimal("2"), "SP", 2020, true, false, false);

        assertThat(resultado.valorIcmsUfDestino()).isEqualByComparingTo("0");
        assertThat(resultado.valorFcpUfDestino()).isEqualByComparingTo("0");
    }

    @Test
    void exclusaoPartilhaLancamargemZeraSoIcmsUfDestinoERemetente() {
        ResultadoDifalPartilha resultado = service.calcular(new BigDecimal("1000"), BigDecimal.ZERO,
                new BigDecimal("18"), new BigDecimal("12"), BigDecimal.ONE, BigDecimal.ONE,
                new BigDecimal("2"), "SP", 2020, false, true, false);

        assertThat(resultado.valorIcmsUfDestino()).isEqualByComparingTo("0");
        assertThat(resultado.valorIcmsUfRemetente()).isEqualByComparingTo("0");
        assertThat(resultado.valorFcpUfDestino()).isEqualByComparingTo("20.00");
    }

    @Test
    void fcpInelegivelZeraSoOFcp() {
        ResultadoDifalPartilha resultado = service.calcular(new BigDecimal("1000"), BigDecimal.ZERO,
                new BigDecimal("18"), new BigDecimal("12"), BigDecimal.ONE, BigDecimal.ONE,
                new BigDecimal("2"), "SP", 2020, false, false, true);

        assertThat(resultado.valorFcpUfDestino()).isEqualByComparingTo("0");
        assertThat(resultado.valorIcmsUfDestino()).isEqualByComparingTo("60.00");
    }
}
