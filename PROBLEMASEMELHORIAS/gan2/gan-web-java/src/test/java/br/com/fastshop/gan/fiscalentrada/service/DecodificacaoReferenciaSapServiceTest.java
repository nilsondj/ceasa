package br.com.fastshop.gan.fiscalentrada.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.fiscalentrada.domain.ReferenciaSapDecodificada;
import org.junit.jupiter.api.Test;

/** Valida o parser de posição fixa de FSAPCTB->REFERENCIA (atualizabasectb.prg:69-77). */
class DecodificacaoReferenciaSapServiceTest {

    private final DecodificacaoReferenciaSapService service = new DecodificacaoReferenciaSapService();

    @Test
    void decodificaCadaSegmentoPelaPosicaoFixa() {
        // NE (entrada) + empresa 1 + filial 14 + documento 001234 + serie 01
        ReferenciaSapDecodificada resultado = service.decodificar("NE1140012340" + "1");

        assertThat(resultado.prefixo()).isEqualTo("NE");
        assertThat(resultado.empresa()).isEqualTo("1");
        assertThat(resultado.filial()).isEqualTo("14");
        assertThat(resultado.numeroDocumento()).isEqualTo("001234");
        assertThat(resultado.serie()).isEqualTo("01");
    }

    @Test
    void chaveErentInsereTresEspacosEntreFilialEDocumento() {
        ReferenciaSapDecodificada referencia = new ReferenciaSapDecodificada("NE", "1", "14", "001234", "01");

        assertThat(service.chaveErent(referencia)).isEqualTo("114   00123401");
    }

    @Test
    void chaveFrsaidNaoTemOPreenchimentoDaChaveErent() {
        ReferenciaSapDecodificada referencia = new ReferenciaSapDecodificada("NS", "1", "14", "001234", "01");

        assertThat(service.chaveFrsaid(referencia)).isEqualTo("11400123401");
    }
}
