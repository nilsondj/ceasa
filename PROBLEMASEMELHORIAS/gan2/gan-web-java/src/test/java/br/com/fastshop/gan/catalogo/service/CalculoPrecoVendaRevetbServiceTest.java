package br.com.fastshop.gan.catalogo.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.catalogo.domain.ResultadoPrecoVendaRevetb;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/** Valida a fórmula de precificação de rtabela_rev() (revetb.prg:666-687). */
class CalculoPrecoVendaRevetbServiceTest {

    private final CalculoPrecoVendaRevetbService service = new CalculoPrecoVendaRevetbService();

    @Test
    void calculaPreco1PorMarkupSobreOCusto() {
        ResultadoPrecoVendaRevetb resultado = service.calcular(
                new BigDecimal("90"), new BigDecimal("10"), BigDecimal.ZERO);

        assertThat(resultado.preco1()).isEqualByComparingTo("100");
        assertThat(resultado.preco2()).isEqualByComparingTo("93");
        assertThat(resultado.preco3()).isEqualByComparingTo("88");
        assertThat(resultado.juros()).isEqualByComparingTo("0");
        assertThat(resultado.margem()).isEqualByComparingTo("10");
    }

    @Test
    void taxaFinanceiraEntraNoDivisorENaMargemMasNaoAlteraPreco2E3SePreco1BaterIgual() {
        ResultadoPrecoVendaRevetb resultado = service.calcular(
                new BigDecimal("80"), new BigDecimal("10"), new BigDecimal("10"));

        assertThat(resultado.preco1()).isEqualByComparingTo("100");
        assertThat(resultado.preco2()).isEqualByComparingTo("93");
        assertThat(resultado.preco3()).isEqualByComparingTo("88");
        assertThat(resultado.juros()).isEqualByComparingTo("10");
        assertThat(resultado.margem()).isEqualByComparingTo("20");
    }
}
