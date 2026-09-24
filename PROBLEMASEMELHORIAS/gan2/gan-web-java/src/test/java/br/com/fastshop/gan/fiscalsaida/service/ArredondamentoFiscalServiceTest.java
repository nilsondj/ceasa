package br.com.fastshop.gan.fiscalsaida.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/** Valida os três comportamentos de arredondamento fiscal do legado, replicados separadamente. */
class ArredondamentoFiscalServiceTest {

    private final ArredondamentoFiscalService service = new ArredondamentoFiscalService();

    @Test
    void arredondarPadraoUsaHalfUp() {
        assertThat(service.arredondarPadrao(new BigDecimal("1.235"), 2)).isEqualByComparingTo("1.24");
    }

    @Test
    void truncarNuncaArredondaParaCima() {
        assertThat(service.truncar(new BigDecimal("1.239"), 2)).isEqualByComparingTo("1.23");
    }

    @Test
    void truncarComValorExato() {
        assertThat(service.truncar(new BigDecimal("10.00"), 2)).isEqualByComparingTo("10.00");
    }

    @Test
    void arredondarAliquotaTruncaQuandoFracaoMenorOuIgualA002() {
        // 12.02 -> fracao 0.02 <= 0.02 -> trunca para 12
        assertThat(service.arredondarAliquota(new BigDecimal("12.015"))).isEqualByComparingTo("12");
    }

    @Test
    void arredondarAliquotaMantemQuandoFracaoMaiorQue002() {
        // 12.03 -> fracao 0.03 > 0.02 -> mantem 12.03
        assertThat(service.arredondarAliquota(new BigDecimal("12.03"))).isEqualByComparingTo("12.03");
    }
}
