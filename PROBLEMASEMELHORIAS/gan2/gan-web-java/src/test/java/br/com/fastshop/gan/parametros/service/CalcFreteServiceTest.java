package br.com.fastshop.gan.parametros.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.parametros.domain.ItemFrete;
import br.com.fastshop.gan.parametros.domain.TabelaFrete;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Valida a fórmula de {@code CalcFret()}: percentual vs. mínimo por unidade, piso, isenção. */
class CalcFreteServiceTest {

    private final CalcFreteService service = new CalcFreteService();

    private TabelaFrete tabela(String percentualLb, String minimoLb, String percentualOutras, String minimoOutras) {
        TabelaFrete t = new TabelaFrete();
        t.setPercentualLinhaBranca(new BigDecimal(percentualLb));
        t.setMinimoLinhaBranca(new BigDecimal(minimoLb));
        t.setPercentualOutrasLinhas(new BigDecimal(percentualOutras));
        t.setMinimoOutrasLinhas(new BigDecimal(minimoOutras));
        return t;
    }

    @Test
    void comPercentualCalculaSobreValorEArredondaAntesDoPiso() {
        TabelaFrete t = tabela("5", "10.00", "0", "0");
        ItemFrete item = new ItemFrete(BigDecimal.ONE, new BigDecimal("1000.00"), true, false);

        BigDecimal frete = service.calcularFreteItem(item, t);

        // 1 * 1000 * 5% = 50.00, acima do minimo (10.00)
        assertThat(frete).isEqualByComparingTo("50.00");
    }

    @Test
    void semPercentualCobraMinimoPorUnidade() {
        TabelaFrete t = tabela("0", "15.00", "0", "0");
        ItemFrete item = new ItemFrete(new BigDecimal("3"), new BigDecimal("100.00"), true, false);

        BigDecimal frete = service.calcularFreteItem(item, t);

        // sem percentual -> minimo * quantidade = 15 * 3 = 45.00
        assertThat(frete).isEqualByComparingTo("45.00");
    }

    @Test
    void aplicaPisoQuandoCalculadoFicaAbaixoDoMinimo() {
        TabelaFrete t = tabela("1", "50.00", "0", "0");
        ItemFrete item = new ItemFrete(BigDecimal.ONE, new BigDecimal("10.00"), true, false);

        BigDecimal frete = service.calcularFreteItem(item, t);

        // 1 * 10 * 1% = 0.10, abaixo do minimo -> usa o minimo (50.00)
        assertThat(frete).isEqualByComparingTo("50.00");
    }

    @Test
    void usaLinhaCorretaConformeFlagLinhaBranca() {
        TabelaFrete t = tabela("0", "0", "0", "20.00");
        ItemFrete item = new ItemFrete(BigDecimal.ONE, new BigDecimal("100.00"), false, false);

        BigDecimal frete = service.calcularFreteItem(item, t);

        assertThat(frete).isEqualByComparingTo("20.00");
    }

    @Test
    void itemIsentoNaoGeraFrete() {
        TabelaFrete t = tabela("5", "10.00", "5", "10.00");
        ItemFrete item = new ItemFrete(BigDecimal.ONE, new BigDecimal("1000.00"), true, true);

        assertThat(service.calcularFreteItem(item, t)).isEqualByComparingTo("0");
    }

    @Test
    void somaFretePorPedido() {
        TabelaFrete t = tabela("0", "10.00", "0", "20.00");
        List<ItemFrete> itens = List.of(
                new ItemFrete(BigDecimal.ONE, new BigDecimal("100.00"), true, false),
                new ItemFrete(BigDecimal.ONE, new BigDecimal("100.00"), false, false),
                new ItemFrete(BigDecimal.ONE, new BigDecimal("100.00"), true, true));

        BigDecimal total = service.calcularFretePedido(itens, t);

        assertThat(total).isEqualByComparingTo("30.00");
    }

    @Test
    void vaiCobrarFreteFalsoQuandoTodosOsCamposZerados() {
        TabelaFrete t = tabela("0", "0", "0", "0");

        assertThat(service.vaiCobrarFrete(t)).isFalse();
    }

    @Test
    void vaiCobrarFreteVerdadeiroQuandoAlgumCampoNaoZerado() {
        TabelaFrete t = tabela("0", "10.00", "0", "0");

        assertThat(service.vaiCobrarFrete(t)).isTrue();
    }
}
