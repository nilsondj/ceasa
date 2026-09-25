package br.com.fastshop.gan.fiscalentrada.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Valida ExRebPosFut() (gan_23f.prg:20776-20810, "WDB CR3618"). */
class PermissaoExclusaoRebatePosServiceTest {

    private final PermissaoExclusaoRebatePosService service = new PermissaoExclusaoRebatePosService();

    @Test
    void criadorDaPosicaoPodeExcluir() {
        assertThat(service.podeExcluir("JOAO", "JOAO", false)).isTrue();
    }

    @Test
    void usuarioMasterSempreExcluiIndependenteDoCriador() {
        assertThat(service.podeExcluir("JOAO", "MARIA", true)).isTrue();
    }

    @Test
    void outroUsuarioNaoMasterNaoPodeExcluir() {
        assertThat(service.podeExcluir("JOAO", "MARIA", false)).isFalse();
    }
}
