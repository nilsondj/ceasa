package br.com.fastshop.gan.fiscalentrada.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.fiscalentrada.domain.ClassificacaoDuplicidadeEntrada;
import org.junit.jupiter.api.Test;

/** Valida a classificação de duplicidade lxm/lxm1 de Reg_NF_Estoq (ganlib1.prg:75739-75760). */
class DuplicidadeNotaEntradaServiceTest {

    private final DuplicidadeNotaEntradaService service = new DuplicidadeNotaEntradaService();

    @Test
    void semNotaConflitanteEhOk() {
        assertThat(service.classificar(false, true, true, false)).isEqualTo(ClassificacaoDuplicidadeEntrada.OK);
    }

    @Test
    void mesmaSerieSemReguaBloqueiaIndependenteDoCfop() {
        assertThat(service.classificar(true, true, false, false))
                .isEqualTo(ClassificacaoDuplicidadeEntrada.BLOQUEADO);
        assertThat(service.classificar(true, true, true, false))
                .isEqualTo(ClassificacaoDuplicidadeEntrada.BLOQUEADO);
    }

    @Test
    void serieDiferenteEhApenasAviso() {
        assertThat(service.classificar(true, false, true, false))
                .isEqualTo(ClassificacaoDuplicidadeEntrada.AVISO);
        assertThat(service.classificar(true, false, false, true))
                .isEqualTo(ClassificacaoDuplicidadeEntrada.AVISO);
    }

    @Test
    void comReguaLigadaMesmaSerieMasCfopDiferenteNaoBloqueiaNemAvisa() {
        assertThat(service.classificar(true, true, false, true)).isEqualTo(ClassificacaoDuplicidadeEntrada.OK);
    }

    @Test
    void comReguaLigadaMesmaSerieEMesmoCfopBloqueia() {
        assertThat(service.classificar(true, true, true, true))
                .isEqualTo(ClassificacaoDuplicidadeEntrada.BLOQUEADO);
    }
}
