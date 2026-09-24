package br.com.fastshop.gan.parametros.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.parametros.domain.ItemFreteRateado;
import br.com.fastshop.gan.parametros.domain.ItemRateioFrete;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Valida {@code frateioFrete()}: rateio proporcional por cubagem, com a última nota absorvendo o resíduo. */
class RateioFreteServiceTest {

    private final RateioFreteService service = new RateioFreteService();

    @Test
    void rateiaProporcionalmenteACubagem() {
        List<ItemRateioFrete> itens = List.of(
                new ItemRateioFrete("NF1", new BigDecimal("25")),
                new ItemRateioFrete("NF2", new BigDecimal("75")));

        List<ItemFreteRateado> resultado = service.ratear(new BigDecimal("100.00"), itens, false);

        assertThat(resultado.get(0).valorRateado()).isEqualByComparingTo("25.00");
        assertThat(resultado.get(1).valorRateado()).isEqualByComparingTo("75.00");
    }

    @Test
    void ultimaNotaAbsorveOResiduoDeArredondamento() {
        // 100 / 3 = 33.33... -> cada uma das 2 primeiras fica com 33.33, a ultima fica com o resto
        List<ItemRateioFrete> itens = List.of(
                new ItemRateioFrete("NF1", BigDecimal.ONE),
                new ItemRateioFrete("NF2", BigDecimal.ONE),
                new ItemRateioFrete("NF3", BigDecimal.ONE));

        List<ItemFreteRateado> resultado = service.ratear(new BigDecimal("100.00"), itens, false);

        assertThat(resultado.get(0).valorRateado()).isEqualByComparingTo("33.33");
        assertThat(resultado.get(1).valorRateado()).isEqualByComparingTo("33.33");
        assertThat(resultado.get(2).valorRateado()).isEqualByComparingTo("33.34");

        BigDecimal soma = resultado.stream().map(ItemFreteRateado::valorRateado).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(soma).isEqualByComparingTo("100.00");
    }

    @Test
    void faturaComTituloJaGeradoLancaExcecao() {
        List<ItemRateioFrete> itens = List.of(new ItemRateioFrete("NF1", BigDecimal.ONE));

        assertThatThrownBy(() -> service.ratear(new BigDecimal("100.00"), itens, true))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("SOMENTE PARA CONSULTA");
    }

    @Test
    void listaVaziaRetornaListaVazia() {
        assertThat(service.ratear(new BigDecimal("100.00"), List.of(), false)).isEmpty();
    }

    @Test
    void umUnicoItemRecebeOValorTotalIntegral() {
        List<ItemRateioFrete> itens = List.of(new ItemRateioFrete("NF1", new BigDecimal("10")));

        List<ItemFreteRateado> resultado = service.ratear(new BigDecimal("123.45"), itens, false);

        assertThat(resultado).hasSize(1);
        assertThat(resultado.get(0).valorRateado()).isEqualByComparingTo("123.45");
    }
}
