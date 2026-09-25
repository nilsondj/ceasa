package br.com.fastshop.gan.fiscalentrada.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.fiscalentrada.domain.ItemDivergenciaCarga;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Valida a tolerância/divergência de recebimento de carga (gan_2.prg:9522,10376-10511). */
class DivergenciaRecebimentoCargaServiceTest {

    private final DivergenciaRecebimentoCargaService service = new DivergenciaRecebimentoCargaService();

    @Test
    void quantidadeRecebidaNuncaPodeExcederAFaturada() {
        assertThat(service.quantidadeRecebidaValida(new BigDecimal("10"), new BigDecimal("10"))).isTrue();
        assertThat(service.quantidadeRecebidaValida(new BigDecimal("10"), new BigDecimal("8"))).isTrue();
        assertThat(service.quantidadeRecebidaValida(new BigDecimal("10"), new BigDecimal("11"))).isFalse();
    }

    @Test
    void quantidadeDivergenteEhAFaturadaMenosARecebida() {
        BigDecimal resultado = service.calcularQuantidadeDivergente(new BigDecimal("10"), new BigDecimal("7"));

        assertThat(resultado).isEqualByComparingTo("3");
    }

    @Test
    void notaComTodosOsItensTotalmenteDevolvidosEhDevolucaoTotal() {
        List<ItemDivergenciaCarga> itens = List.of(
                new ItemDivergenciaCarga(new BigDecimal("5"), new BigDecimal("5"), BigDecimal.ZERO),
                new ItemDivergenciaCarga(new BigDecimal("3"), new BigDecimal("1"), new BigDecimal("2")));

        assertThat(service.notaDevolvidaTotalmente(itens)).isTrue();
    }

    @Test
    void notaComAoMenosUmItemParcialmenteRecebidoNaoEhDevolucaoTotal() {
        List<ItemDivergenciaCarga> itens = List.of(
                new ItemDivergenciaCarga(new BigDecimal("5"), new BigDecimal("5"), BigDecimal.ZERO),
                new ItemDivergenciaCarga(new BigDecimal("3"), new BigDecimal("1"), BigDecimal.ZERO));

        assertThat(service.notaDevolvidaTotalmente(itens)).isFalse();
    }

    @Test
    void atalhoDevolucaoTotalSoAplicaForaDoWms() {
        assertThat(service.atalhoDevolucaoTotalAplicavel(false)).isTrue();
        assertThat(service.atalhoDevolucaoTotalAplicavel(true)).isFalse();
    }
}
