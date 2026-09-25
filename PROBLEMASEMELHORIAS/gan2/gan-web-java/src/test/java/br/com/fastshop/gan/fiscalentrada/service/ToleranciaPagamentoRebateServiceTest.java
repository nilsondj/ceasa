package br.com.fastshop.gan.fiscalentrada.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.fiscalsaida.service.ArredondamentoFiscalService;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/** Valida a reconciliação de rebate de cpmail.prg (Etapa 02/19, linhas 266-278). */
class ToleranciaPagamentoRebateServiceTest {

    private final ToleranciaPagamentoRebateService service =
            new ToleranciaPagamentoRebateService(new ArredondamentoFiscalService());

    @Test
    void calcularValorTotalFichaSemIpiNemIcms() {
        BigDecimal resultado = service.calcularValorTotalFicha(
                new BigDecimal("10"), new BigDecimal("100"), BigDecimal.ZERO, BigDecimal.ZERO);

        assertThat(resultado).isEqualByComparingTo("1000.00");
    }

    @Test
    void calcularValorTotalFichaAplicaIpiEIcms() {
        BigDecimal resultado = service.calcularValorTotalFicha(
                new BigDecimal("2"), new BigDecimal("100"), BigDecimal.ZERO, new BigDecimal("50"));

        assertThat(resultado).isEqualByComparingTo("100.00");
    }

    @Test
    void valorRecebidoNuncaUltrapassaOTotalDaFicha() {
        assertThat(service.calcularValorRecebido(new BigDecimal("150"), new BigDecimal("100")))
                .isEqualByComparingTo("100");
        assertThat(service.calcularValorRecebido(new BigDecimal("50"), new BigDecimal("100")))
                .isEqualByComparingTo("50");
    }

    @Test
    void toleranciaEhEstritamenteMenorQueDoisReais() {
        assertThat(service.pago(new BigDecimal("100"), new BigDecimal("98.50"))).isTrue();
        assertThat(service.pago(new BigDecimal("100"), new BigDecimal("98.00"))).isFalse();
        assertThat(service.pago(new BigDecimal("100"), new BigDecimal("97.99"))).isFalse();
    }
}
