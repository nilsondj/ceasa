package br.com.fastshop.gan.fiscalentrada.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Valida fornedi() (gan_467.prg:57660-57692). */
class FornecedorParticipaReposicaoAutomaticaServiceTest {

    private final FornecedorParticipaReposicaoAutomaticaService service =
            new FornecedorParticipaReposicaoAutomaticaService();

    @Test
    void executorEdifatParticipa() {
        assertThat(service.participa("EDIFAT")).isTrue();
    }

    @Test
    void executorEdiRelatorioNaoParticipa() {
        assertThat(service.participa("EDI")).isFalse();
    }

    @Test
    void semEdiGerNaoParticipa() {
        assertThat(service.participa(null)).isFalse();
    }
}
