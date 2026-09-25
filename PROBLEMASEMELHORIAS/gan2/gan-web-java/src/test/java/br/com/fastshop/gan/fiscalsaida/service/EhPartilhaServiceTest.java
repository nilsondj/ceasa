package br.com.fastshop.gan.fiscalsaida.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Valida {@code EhPartilha()}: as cinco condições cumulativas de elegibilidade a DIFAL/Partilha. */
class EhPartilhaServiceTest {

    private final EhPartilhaService service = new EhPartilhaService();

    @Test
    void todasCondicoesVerdadeirasEhElegivel() {
        assertThat(service.aplicavel(true, true, false, true, false)).isTrue();
    }

    @Test
    void operacaoInternaNuncaEhElegivel() {
        assertThat(service.aplicavel(true, false, false, true, false)).isFalse();
    }

    @Test
    void clienteContribuinteNuncaEhElegivel() {
        assertThat(service.aplicavel(true, true, true, true, false)).isFalse();
    }

    @Test
    void tipoMovimentoNaoElegivelBloqueia() {
        assertThat(service.aplicavel(true, true, false, false, false)).isFalse();
    }

    @Test
    void retiradaEmLojaV400NuncaEhElegivel() {
        assertThat(service.aplicavel(true, true, false, true, true)).isFalse();
    }

    @Test
    void antesDaDataDeVigenciaNuncaEhElegivel() {
        assertThat(service.aplicavel(false, true, false, true, false)).isFalse();
    }
}
