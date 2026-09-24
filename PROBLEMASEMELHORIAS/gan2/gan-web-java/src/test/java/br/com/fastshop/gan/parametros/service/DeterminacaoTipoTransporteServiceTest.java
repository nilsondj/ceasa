package br.com.fastshop.gan.parametros.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.parametros.domain.TipoTransporte;
import org.junit.jupiter.api.Test;

/** Valida a replicação literal (assimétrica, não corrigida) de {@code FindTipTransp()}. */
class DeterminacaoTipoTransporteServiceTest {

    private final DeterminacaoTipoTransporteService service = new DeterminacaoTipoTransporteService();

    @Test
    void transportadoraDoPedidoEhFastShopRetornaFP() {
        assertThat(service.determinar(true, false, false, false)).isEqualTo(TipoTransporte.FP);
    }

    @Test
    void itemComTransportadoraEncontradaEmEcidentcepRetornaFTC() {
        assertThat(service.determinar(false, true, true, false)).isEqualTo(TipoTransporte.FTC);
    }

    @Test
    void itemComTransportadoraNaoEncontradaEmEcidentcepRetornaFTT() {
        assertThat(service.determinar(false, true, false, false)).isEqualTo(TipoTransporte.FTT);
    }

    @Test
    void semTransportadoraDoItemEEncontradaEmScadgerRetornaFTT() {
        // ramo assimetrico: aqui "encontrada" -> FTT (oposto do ramo com item preenchido)
        assertThat(service.determinar(false, false, false, true)).isEqualTo(TipoTransporte.FTT);
    }

    @Test
    void semTransportadoraDoItemENaoEncontradaEmScadgerRetornaFTC() {
        assertThat(service.determinar(false, false, false, false)).isEqualTo(TipoTransporte.FTC);
    }
}
