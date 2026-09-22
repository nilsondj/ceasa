package br.com.fastshop.gan.estoque.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class CustoMedioServiceTest {

    private final CustoMedioService service = new CustoMedioService();

    @Test
    void primeiraEntradaSemSaldoAnteriorUsaCustoDaEntrada() {
        BigDecimal resultado = service.calcularNovoCustoMedio(
                BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("10.00"), new BigDecimal("5"));

        assertThat(resultado).isEqualByComparingTo("10.0000");
    }

    @Test
    void mediaPonderadaEntreSaldoExistenteENovaEntrada() {
        // 10 unidades a custo 8,00 + 10 unidades entrando a custo 12,00 => media 10,00
        BigDecimal resultado = service.calcularNovoCustoMedio(
                new BigDecimal("8.00"), new BigDecimal("10"), new BigDecimal("12.00"), new BigDecimal("10"));

        assertThat(resultado).isEqualByComparingTo("10.0000");
    }

    @Test
    void ponderaProporcionalmenteQuandoQuantidadesDiferem() {
        // 90 unidades a custo 5,00 + 10 unidades entrando a custo 15,00 => (450+150)/100 = 6,00
        BigDecimal resultado = service.calcularNovoCustoMedio(
                new BigDecimal("5.00"), new BigDecimal("90"), new BigDecimal("15.00"), new BigDecimal("10"));

        assertThat(resultado).isEqualByComparingTo("6.0000");
    }
}
