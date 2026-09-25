package br.com.fastshop.gan.fiscalentrada.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.fiscalentrada.domain.TipoDocumentoEntrada;
import org.junit.jupiter.api.Test;

/** Valida a lista fixa de tipos proibidos de cancelamento (canc_dev.prg:219-222). */
class TipoDocumentoBloqueadoCancelamentoEntradaServiceTest {

    private final TipoDocumentoBloqueadoCancelamentoEntradaService service =
            new TipoDocumentoBloqueadoCancelamentoEntradaService();

    @Test
    void tiposNaListaFixaSaoProibidos() {
        assertThat(service.permiteCancelamento(TipoDocumentoEntrada.XD)).isFalse();
        assertThat(service.permiteCancelamento(TipoDocumentoEntrada.R2)).isFalse();
        assertThat(service.permiteCancelamento(TipoDocumentoEntrada.W8)).isFalse();
        assertThat(service.permiteCancelamento(TipoDocumentoEntrada.J8)).isFalse();
        assertThat(service.permiteCancelamento(TipoDocumentoEntrada.B8)).isFalse();
        assertThat(service.permiteCancelamento(TipoDocumentoEntrada.K8)).isFalse();
        assertThat(service.permiteCancelamento(TipoDocumentoEntrada.O8)).isFalse();
    }

    @Test
    void tiposForaDaListaSaoPermitidos() {
        assertThat(service.permiteCancelamento(TipoDocumentoEntrada.DV)).isTrue();
        assertThat(service.permiteCancelamento(TipoDocumentoEntrada.CG)).isTrue();
        assertThat(service.permiteCancelamento(TipoDocumentoEntrada.AG)).isTrue();
    }
}
