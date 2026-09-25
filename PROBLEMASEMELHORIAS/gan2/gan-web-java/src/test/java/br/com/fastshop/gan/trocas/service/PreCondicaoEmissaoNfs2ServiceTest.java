package br.com.fastshop.gan.trocas.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Valida os bloqueios de pré-condição de DigNFS2()/verif_s2() (trocas.prg:395-439). */
class PreCondicaoEmissaoNfs2ServiceTest {

    private final PreCondicaoEmissaoNfs2Service service = new PreCondicaoEmissaoNfs2Service();

    @Test
    void ambasAsCondicoesSatisfeitasLiberaEmissao() {
        assertThat(service.podeEmitir(true, true)).isTrue();
    }

    @Test
    void semOrmNaoCanceladaBloqueia() {
        assertThat(service.podeEmitir(false, true)).isFalse();
    }

    @Test
    void semValidacaoSefazOuContingenciaBloqueia() {
        assertThat(service.podeEmitir(true, false)).isFalse();
    }
}
