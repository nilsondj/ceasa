package br.com.fastshop.gan.trocas.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.fiscalentrada.domain.TipoDocumentoEntrada;
import br.com.fastshop.gan.fiscalsaida.domain.TipoDocumentoFiscal;
import org.junit.jupiter.api.Test;

/** Valida o mapeamento efetivo de DigNFS2 (trocas.prg:453-1427). */
class MapeamentoTipoDocumentoDevolucaoServiceTest {

    private final MapeamentoTipoDocumentoDevolucaoService service = new MapeamentoTipoDocumentoDevolucaoService();

    @Test
    void mapeiaCadaOrigemConfirmadaParaOAlvoCorreto() {
        assertThat(service.mapear(TipoDocumentoFiscal.R5)).contains(TipoDocumentoEntrada.D5);
        assertThat(service.mapear(TipoDocumentoFiscal.RM)).contains(TipoDocumentoEntrada.RR);
        assertThat(service.mapear(TipoDocumentoFiscal.RB)).contains(TipoDocumentoEntrada.RR);
        assertThat(service.mapear(TipoDocumentoFiscal.RU)).contains(TipoDocumentoEntrada.RR);
        assertThat(service.mapear(TipoDocumentoFiscal.VM)).contains(TipoDocumentoEntrada.DV);
        assertThat(service.mapear(TipoDocumentoFiscal.N3)).contains(TipoDocumentoEntrada.N4);
        assertThat(service.mapear(TipoDocumentoFiscal.W1)).contains(TipoDocumentoEntrada.W2);
        assertThat(service.mapear(TipoDocumentoFiscal.W5)).contains(TipoDocumentoEntrada.W2);
        assertThat(service.mapear(TipoDocumentoFiscal.W3)).contains(TipoDocumentoEntrada.W4);
    }

    @Test
    void origemSemMapeamentoConfirmadoRetornaVazio() {
        assertThat(service.mapear(TipoDocumentoFiscal.VN)).isEmpty();
        assertThat(service.mapear(TipoDocumentoFiscal.XF)).isEmpty();
        assertThat(service.mapear(TipoDocumentoFiscal.CI)).isEmpty();
    }
}
