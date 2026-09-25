package br.com.fastshop.gan.fiscalentrada.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.fiscalentrada.domain.TipoDocumentoEntrada;
import org.junit.jupiter.api.Test;

/** Valida {@code if lAutom .and. C1 != "AG"} de Reg_NF_Estoq. */
class RestricaoTipoDocumentoAutomaticoServiceTest {

    private final RestricaoTipoDocumentoAutomaticoService service = new RestricaoTipoDocumentoAutomaticoService();

    @Test
    void entradaAutomaticaSoAceitaAg() {
        assertThat(service.permiteLancamento(true, TipoDocumentoEntrada.AG)).isTrue();
        assertThat(service.permiteLancamento(true, TipoDocumentoEntrada.CG)).isFalse();
    }

    @Test
    void entradaManualAceitaQualquerTipo() {
        assertThat(service.permiteLancamento(false, TipoDocumentoEntrada.CG)).isTrue();
        assertThat(service.permiteLancamento(false, TipoDocumentoEntrada.AG)).isTrue();
        assertThat(service.permiteLancamento(false, TipoDocumentoEntrada.DV)).isTrue();
    }
}
