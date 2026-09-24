package br.com.fastshop.gan.fiscalsaida.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.fiscalsaida.domain.ResultadoIcmsSt;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Valida base/valor de ICMS-ST, incluindo a trava em zero e a zeragem por imunidade. */
class CalculoIcmsStServiceTest {

    private CalculoIcmsStService service;

    @BeforeEach
    void setUp() {
        service = new CalculoIcmsStService(new ArredondamentoFiscalService());
    }

    @Test
    void calculoBasicoOperacaoInterna() {
        ResultadoIcmsSt resultado = service.calcular(new BigDecimal("1000"), BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("40"), new BigDecimal("18"), new BigDecimal("18"), BigDecimal.ONE,
                BigDecimal.ZERO, false, false, false);

        assertThat(resultado.baseCalculoIcmsSt()).isEqualByComparingTo("1400.00");
        assertThat(resultado.valorIcmsNormal()).isEqualByComparingTo("180.00");
        assertThat(resultado.valorIcmsSt()).isEqualByComparingTo("72.00");
    }

    @Test
    void icmsStNuncaFicaNegativo() {
        ResultadoIcmsSt resultado = service.calcular(new BigDecimal("1000"), BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, new BigDecimal("18"), new BigDecimal("5"), BigDecimal.ONE,
                BigDecimal.ZERO, false, false, false);

        assertThat(resultado.valorIcmsSt()).isEqualByComparingTo("0");
    }

    @Test
    void produtoImuneZeraTudo() {
        ResultadoIcmsSt resultado = service.calcular(new BigDecimal("1000"), BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("40"), new BigDecimal("18"), new BigDecimal("18"), BigDecimal.ONE,
                BigDecimal.ZERO, false, false, true);

        assertThat(resultado.baseCalculoIcmsSt()).isEqualByComparingTo("0");
        assertThat(resultado.valorIcmsSt()).isEqualByComparingTo("0");
        assertThat(resultado.valorIcmsNormal()).isEqualByComparingTo("0");
    }

    @Test
    void interestadualComExcecaoRegra7UsaAliquotaReduzidaParaDeduzirIcmsNormal() {
        ResultadoIcmsSt resultado = service.calcular(new BigDecimal("1000"), BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("40"), new BigDecimal("18"), new BigDecimal("12"), BigDecimal.ONE,
                BigDecimal.ZERO, true, true, false);

        // aliquotaStReduzida = 12*1=12 < 18 (normal) e excecao aplicavel -> valorIcmsNormal = 1000*12/100=120
        assertThat(resultado.valorIcmsNormal()).isEqualByComparingTo("120.00");
    }

    @Test
    void fatorReducaoBaseAplicadoNaBaseFinalDoSt() {
        ResultadoIcmsSt resultado = service.calcular(new BigDecimal("1000"), BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("40"), new BigDecimal("18"), new BigDecimal("18"), new BigDecimal("0.5"),
                BigDecimal.ZERO, false, false, false);

        // baseCalcIcmsSt bruta = 1400; final = 1400*0.5 = 700.00
        assertThat(resultado.baseCalculoIcmsSt()).isEqualByComparingTo("700.00");
    }
}
