package br.com.fastshop.gan.financeiro.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Valida LifeTimePedido() (ganlib2.prg:75686). */
class PrazoValidadePedidoBoletoServiceTest {

    private final PrazoValidadePedidoBoletoService service = new PrazoValidadePedidoBoletoService();

    @Test
    void condicaoDiferenteDeBoletoUsaPrazoPadraoDeSeisDias() {
        int prazo = service.calcularPrazoDias("01", "05", false, false, null, null);

        assertThat(prazo).isEqualTo(6);
    }

    @Test
    void condicaoDiferenteDeBoletoNaTabela61UsaNoventaDias() {
        int prazo = service.calcularPrazoDias("01", "61", false, false, null, null);

        assertThat(prazo).isEqualTo(90);
    }

    @Test
    void boletoCorporativoParaPessoaJuridicaUsaDiasBaseMaisSeis() {
        int prazo = service.calcularPrazoDias("BO", "10", true, true, 20, null);

        assertThat(prazo).isEqualTo(26);
    }

    @Test
    void boletoCorporativoParaPessoaFisicaNaoUsaORamoCorporativo() {
        int prazo = service.calcularPrazoDias("BO", "10", true, false, 20, null);

        assertThat(prazo).isEqualTo(6);
    }

    @Test
    void boletoComPrazoExplicitoUsaPrazoMaisCinco() {
        int prazo = service.calcularPrazoDias("BO", "10", false, false, null, 3);

        assertThat(prazo).isEqualTo(8);
    }

    @Test
    void boletoSemPrazoExplicitoNemCorporativoUsaPrazoPadrao() {
        int prazo = service.calcularPrazoDias("BO", "10", false, false, null, null);

        assertThat(prazo).isEqualTo(6);
        assertThat(service.calcularPrazoDias("BO", "10", false, false, null, 0)).isEqualTo(6);
    }
}
