package br.com.fastshop.gan.financeiro.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.financeiro.domain.AlcadaCredito;
import br.com.fastshop.gan.financeiro.domain.GerenciaTabelaFilial;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Valida o cálculo de alçada de liberação de crédito — equivalente a {@code TrazAlcadaCredito}
 * (`libera_credito.prg:608-764`).
 */
class AlcadaCreditoServiceTest {

    private final AlcadaCreditoService service = new AlcadaCreditoService();

    @Test
    void masterTemAlcadaIrrestrita() {
        AlcadaCredito alcada = service.calcularAlcada(List.of(), List.of(), true, false);

        assertThat(alcada.permiteTabela("qualquer")).isTrue();
        assertThat(alcada.permiteFilial("qualquer")).isTrue();
    }

    @Test
    void gerenteDeLojaNaoRegionalTemAlcadaIrrestrita() {
        AlcadaCredito alcada = service.calcularAlcada(List.of(), List.of(), false, true);

        assertThat(alcada.permiteTabela("91")).isTrue();
        assertThat(alcada.permiteFilial("05")).isTrue();
    }

    @Test
    void gerenciaTabelaEcommerceConcedeAcessoATodasAsFiliais() {
        AlcadaCredito alcada = service.calcularAlcada(
                List.of(new GerenciaTabelaFilial("92", "01", true)), List.of(), false, false);

        assertThat(alcada.permiteTabela("92")).isTrue();
        assertThat(alcada.permiteFilial("99")).isTrue();
    }

    @Test
    void gerenciaTabelaCorporativoRestringeAFilialMatriz() {
        AlcadaCredito alcada = service.calcularAlcada(
                List.of(new GerenciaTabelaFilial("74", "01", true)), List.of(), false, false);

        assertThat(alcada.permiteTabela("74")).isTrue();
        assertThat(alcada.permiteFilial("00")).isTrue();
        assertThat(alcada.permiteFilial("01")).isFalse();
    }

    @Test
    void gerenciaDeQualquerTabelaConcedeAcessoAListaDeCasamento() {
        AlcadaCredito alcada = service.calcularAlcada(
                List.of(new GerenciaTabelaFilial("91", "05", true)), List.of(), false, false);

        assertThat(alcada.permiteTabela("LC")).isTrue();
        assertThat(alcada.permiteTabela("91")).isTrue();
        assertThat(alcada.permiteFilial("05")).isTrue();
        assertThat(alcada.permiteFilial("06")).isFalse();
    }

    @Test
    void gerenciaInativaNaoConcedeAcesso() {
        AlcadaCredito alcada = service.calcularAlcada(
                List.of(new GerenciaTabelaFilial("91", "05", false)), List.of(), false, false);

        assertThat(alcada.permiteTabela("91")).isFalse();
    }

    @Test
    void entradaDeReguaAdicionaTabelaEFilialEspecificas() {
        AlcadaCredito alcada = service.calcularAlcada(List.of(), List.of("91-01"), false, false);

        assertThat(alcada.permiteTabela("91")).isTrue();
        assertThat(alcada.permiteFilial("01")).isTrue();
        assertThat(alcada.permiteTabela("92")).isFalse();
    }

    @Test
    void entradaDeReguaComTtResetaERestringeAcessoTotal() {
        AlcadaCredito alcada = service.calcularAlcada(
                List.of(new GerenciaTabelaFilial("91", "01", true)), List.of("TT-TT"), false, false);

        assertThat(alcada.permiteTabela("qualquer-outra")).isTrue();
        assertThat(alcada.permiteFilial("qualquer-outra")).isTrue();
    }
}
