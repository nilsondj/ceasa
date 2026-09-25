package br.com.fastshop.gan.fiscalsaida.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.fiscalsaida.domain.TipoServicoNfse;
import org.junit.jupiter.api.Test;

/** Valida {@code CancServNFServ()}: cancelamento automático de NFS-e por tipo de serviço. */
class CancelamentoServicoPorTipoServiceTest {

    private final CancelamentoServicoPorTipoService service = new CancelamentoServicoPorTipoService();

    @Test
    void suporteDigitalNioFastPrimeSempreCancelamAutomaticamente() {
        assertThat(service.podeCancelarAutomaticamente(TipoServicoNfse.SUPORTE_DIGITAL, 5)).isTrue();
        assertThat(service.podeCancelarAutomaticamente(TipoServicoNfse.NIO, 5)).isTrue();
        assertThat(service.podeCancelarAutomaticamente(TipoServicoNfse.FAST_PRIME, 5)).isTrue();
    }

    @Test
    void instalacaoSoCancelaAutomaticamenteQuandoUnicoServicoNaNota() {
        assertThat(service.podeCancelarAutomaticamente(TipoServicoNfse.INSTALACAO, 1)).isTrue();
        assertThat(service.podeCancelarAutomaticamente(TipoServicoNfse.INSTALACAO, 2)).isFalse();
    }

    @Test
    void outroNuncaCancelaAutomaticamente() {
        assertThat(service.podeCancelarAutomaticamente(TipoServicoNfse.OUTRO, 1)).isFalse();
    }
}
