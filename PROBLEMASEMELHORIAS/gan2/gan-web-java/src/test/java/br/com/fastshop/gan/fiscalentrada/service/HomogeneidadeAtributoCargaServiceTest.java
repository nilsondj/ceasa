package br.com.fastshop.gan.fiscalentrada.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Valida a homogeneidade de carga (Crossdocking/número de série, gan_1.prg:665-699). */
class HomogeneidadeAtributoCargaServiceTest {

    private final HomogeneidadeAtributoCargaService service = new HomogeneidadeAtributoCargaService();

    @Test
    void primeiraNfDaCargaSempreEhCompativel() {
        assertThat(service.compativel(false, false, true)).isTrue();
        assertThat(service.compativel(false, true, false)).isTrue();
    }

    @Test
    void nfSeguinteComMesmoAtributoEhCompativel() {
        assertThat(service.compativel(true, true, true)).isTrue();
        assertThat(service.compativel(true, false, false)).isTrue();
    }

    @Test
    void nfSeguinteComAtributoDivergenteEhRejeitada() {
        assertThat(service.compativel(true, true, false)).isFalse();
        assertThat(service.compativel(true, false, true)).isFalse();
    }
}
