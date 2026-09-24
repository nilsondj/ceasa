package br.com.fastshop.gan.listacasamento.homologacao.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.listacasamento.homologacao.domain.FichaHomologacao;
import br.com.fastshop.gan.listacasamento.homologacao.domain.TipoAprovacaoFicha;
import org.junit.jupiter.api.Test;

/** Valida o workflow paralelo de aprovação (`xmn==6`) e o gate de efetivação. */
class AprovacaoFichaHomologacaoServiceTest {

    private final AprovacaoFichaHomologacaoService service = new AprovacaoFichaHomologacaoService();

    @Test
    void aprovacaoValidaGravaUsuarioEData() {
        FichaHomologacao ficha = new FichaHomologacao();

        service.aprovar(ficha, TipoAprovacaoFicha.COMERCIAL, "user1", true, false, true);

        assertThat(ficha.getUsuarioAprovacaoComercial()).isEqualTo("user1");
        assertThat(ficha.getDataAprovacaoComercial()).isNotNull();
    }

    @Test
    void mdmAtivoBloqueiaQualquerAprovacao() {
        FichaHomologacao ficha = new FichaHomologacao();

        assertThatThrownBy(() -> service.aprovar(ficha, TipoAprovacaoFicha.COMERCIAL, "user1", true, true, true))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("MDM ATIVO");
    }

    @Test
    void camposObrigatoriosNaoPreenchidosBloqueiaAprovacao() {
        FichaHomologacao ficha = new FichaHomologacao();

        assertThatThrownBy(() -> service.aprovar(ficha, TipoAprovacaoFicha.COMERCIAL, "user1", true, false, false))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("CAMPOS NAO PREENCHIDOS");
    }

    @Test
    void usuarioNaoAutorizadoLancaExcecao() {
        FichaHomologacao ficha = new FichaHomologacao();

        assertThatThrownBy(() -> service.aprovar(ficha, TipoAprovacaoFicha.COMERCIAL, "user1", false, false, true))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void aprovacaoJaExistenteNaoESobrescrita() {
        FichaHomologacao ficha = new FichaHomologacao();
        service.aprovar(ficha, TipoAprovacaoFicha.COMERCIAL, "user1", true, false, true);

        service.aprovar(ficha, TipoAprovacaoFicha.COMERCIAL, "outroUser", true, false, true);

        assertThat(ficha.getUsuarioAprovacaoComercial()).isEqualTo("user1");
    }

    @Test
    void podeAprovarEmQualquerOrdemPoisEParalela() {
        FichaHomologacao ficha = new FichaHomologacao();

        service.aprovar(ficha, TipoAprovacaoFicha.CADASTRO, "user1", true, false, true);

        assertThat(ficha.temAprovacao(TipoAprovacaoFicha.CADASTRO)).isTrue();
        assertThat(ficha.temAprovacao(TipoAprovacaoFicha.COMERCIAL)).isFalse();
    }

    @Test
    void naoElegivelMpDoBemFicaProntaSemAprovacaoContabil() {
        FichaHomologacao ficha = new FichaHomologacao();
        ficha.setElegivelMpDoBem(false);
        service.aprovar(ficha, TipoAprovacaoFicha.COMERCIAL, "u", true, false, true);
        service.aprovar(ficha, TipoAprovacaoFicha.FINANCEIRA, "u", true, false, true);
        service.aprovar(ficha, TipoAprovacaoFicha.CADASTRO, "u", true, false, true);

        assertThat(ficha.prontaParaEfetivacao()).isTrue();
    }

    @Test
    void elegivelMpDoBemExigeAprovacaoContabilParaFicarPronta() {
        FichaHomologacao ficha = new FichaHomologacao();
        ficha.setElegivelMpDoBem(true);
        service.aprovar(ficha, TipoAprovacaoFicha.COMERCIAL, "u", true, false, true);
        service.aprovar(ficha, TipoAprovacaoFicha.FINANCEIRA, "u", true, false, true);
        service.aprovar(ficha, TipoAprovacaoFicha.CADASTRO, "u", true, false, true);

        assertThat(ficha.prontaParaEfetivacao()).isFalse();

        service.aprovarContabil(ficha, "u", true, false, true, true);

        assertThat(ficha.prontaParaEfetivacao()).isTrue();
        assertThat(ficha.getIncentivoMpDoBem()).isTrue();
    }
}
