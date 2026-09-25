package br.com.fastshop.gan.fiscalentrada.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.fiscalentrada.domain.AtualizacaoVinculoDevolucao;
import org.junit.jupiter.api.Test;

/** Valida o vínculo FRSAID.SNFENTR/SSERIE_DV gravado após emissão de NF de devolução (gan_1.prg:18358-18362). */
class VinculoDevolucaoVendaServiceTest {

    private final VinculoDevolucaoVendaService service = new VinculoDevolucaoVendaService();

    @Test
    void gerarVinculoPreencheSnfentrESerieEZeraSmovst() {
        AtualizacaoVinculoDevolucao vinculo = service.gerarVinculo(123456L, "01");

        assertThat(vinculo.snfentr()).isEqualTo(123456L);
        assertThat(vinculo.sserieDv()).isEqualTo("01");
        assertThat(vinculo.smovst()).isFalse();
    }
}
