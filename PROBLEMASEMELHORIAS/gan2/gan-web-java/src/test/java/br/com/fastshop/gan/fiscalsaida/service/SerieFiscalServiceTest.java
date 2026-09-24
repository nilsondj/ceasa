package br.com.fastshop.gan.fiscalsaida.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.fiscalsaida.domain.CanalEmissaoFiscal;
import br.com.fastshop.gan.fiscalsaida.domain.TipoDocumentoFiscal;
import br.com.fastshop.gan.parametros.domain.ParametroFilial;
import org.junit.jupiter.api.Test;

/** Valida {@code GetSerie()}: seleção de campo por tipo e o algoritmo de decremento. */
class SerieFiscalServiceTest {

    private final SerieFiscalService service = new SerieFiscalService();

    private ParametroFilial parametro() {
        ParametroFilial p = new ParametroFilial();
        p.setPserie("X5");
        p.setPserieDocNaoFiscal("D1");
        p.setPserieMovFin("M1");
        p.setPserieSat("S1");
        p.setPserieNfc("N1");
        p.setPserieCancelamentoTroca("C1");
        return p;
    }

    @Test
    void selecionaSeriePadraoParaTipoNaoEspecial() {
        assertThat(service.serieParaTipo(parametro(), TipoDocumentoFiscal.VF, false)).isEqualTo("X5");
    }

    @Test
    void selecionaSerieNaoFiscalParaXf() {
        assertThat(service.serieParaTipo(parametro(), TipoDocumentoFiscal.XF, false)).isEqualTo("D1");
    }

    @Test
    void selecionaSerieMovFinParaMf() {
        assertThat(service.serieParaTipo(parametro(), TipoDocumentoFiscal.MF, false)).isEqualTo("M1");
    }

    @Test
    void movimentoCancelamentoTrocaTemPrecedenciaSobreOTipo() {
        assertThat(service.serieParaTipo(parametro(), TipoDocumentoFiscal.VF, true)).isEqualTo("C1");
    }

    @Test
    void selecionaSeriePorCanal() {
        assertThat(service.serieParaCanal(parametro(), CanalEmissaoFiscal.SAT)).isEqualTo("S1");
        assertThat(service.serieParaCanal(parametro(), CanalEmissaoFiscal.NFCE)).isEqualTo("N1");
    }

    @Test
    void decrementoU1ViraUn() {
        assertThat(service.decrementarSerie("U1")).isEqualTo("UN");
    }

    @Test
    void decrementoUoViraUm() {
        assertThat(service.decrementarSerie("UO")).isEqualTo("UM");
    }

    @Test
    void decrementoTerminandoEmALetraViraDigito9() {
        assertThat(service.decrementarSerie("XA")).isEqualTo("X9");
    }

    @Test
    void decrementoDigitoMaiorQueUmDecrementaODigito() {
        assertThat(service.decrementarSerie("X5")).isEqualTo("X4");
    }

    @Test
    void decrementoDeSerieVaziaLancaExcecao() {
        assertThatThrownBy(() -> service.decrementarSerie(""))
                .isInstanceOf(RegraNegocioException.class);
    }
}
