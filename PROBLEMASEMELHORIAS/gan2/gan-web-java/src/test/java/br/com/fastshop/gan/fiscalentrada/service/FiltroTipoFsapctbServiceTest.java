package br.com.fastshop.gan.fiscalentrada.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Valida o filtro TIPO IN ("DR","KR") de atualizabasectb.prg. */
class FiltroTipoFsapctbServiceTest {

    private final FiltroTipoFsapctbService service = new FiltroTipoFsapctbService();

    @Test
    void tiposDrEKrSaoElegiveis() {
        assertThat(service.elegivelParaProcessamento("DR")).isTrue();
        assertThat(service.elegivelParaProcessamento("KR")).isTrue();
    }

    @Test
    void outrosTiposSaoIgnorados() {
        assertThat(service.elegivelParaProcessamento("DZ")).isFalse();
        assertThat(service.elegivelParaProcessamento("ZQ")).isFalse();
    }
}
