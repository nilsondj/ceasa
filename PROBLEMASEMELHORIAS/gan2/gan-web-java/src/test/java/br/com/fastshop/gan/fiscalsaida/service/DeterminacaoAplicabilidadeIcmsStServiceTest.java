package br.com.fastshop.gan.fiscalsaida.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Valida {@code TemICMS_ST()}/{@code asubtrib()}: aplicabilidade de ICMS-ST a um item. */
class DeterminacaoAplicabilidadeIcmsStServiceTest {

    private final DeterminacaoAplicabilidadeIcmsStService service = new DeterminacaoAplicabilidadeIcmsStService();

    @Test
    void semExcecaoCadastradaNaoAplica() {
        assertThat(service.aplicavel(false, false, false)).isFalse();
    }

    @Test
    void comExcecaoCadastradaAplica() {
        assertThat(service.aplicavel(true, false, false)).isTrue();
    }

    @Test
    void cargaLiquidaDispensaMesmoComExcecaoCadastrada() {
        assertThat(service.aplicavel(true, true, false)).isFalse();
    }

    @Test
    void produtoImuneSempreDispensa() {
        assertThat(service.aplicavel(true, false, true)).isFalse();
    }
}
