package br.com.fastshop.gan.trocas.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.cadastros.domain.TipoPessoa;
import br.com.fastshop.gan.fiscalsaida.service.IsContribuinteService;
import br.com.fastshop.gan.trocas.domain.RotaEmissaoDevolucao;
import org.junit.jupiter.api.Test;

/** Valida a escolha de rota entre entradaPJ() e DigNFS2() via IsContribuinteService. */
class RotaDevolucaoFiscalServiceTest {

    private final RotaDevolucaoFiscalService service = new RotaDevolucaoFiscalService(new IsContribuinteService());

    @Test
    void pessoaJuridicaContribuinteVaiParaEntradaFiscalCompleta() {
        RotaEmissaoDevolucao rota = service.determinar(TipoPessoa.JURIDICA, "123456", false, false, false);

        assertThat(rota).isEqualTo(RotaEmissaoDevolucao.ENTRADA_FISCAL_COMPLETA);
    }

    @Test
    void pessoaFisicaVaiParaNfSerie2Simplificada() {
        RotaEmissaoDevolucao rota = service.determinar(TipoPessoa.FISICA, null, false, false, false);

        assertThat(rota).isEqualTo(RotaEmissaoDevolucao.NF_SERIE_2_SIMPLIFICADA);
    }

    @Test
    void pessoaJuridicaIsentaVaiParaNfSerie2Simplificada() {
        RotaEmissaoDevolucao rota = service.determinar(TipoPessoa.JURIDICA, "123456", true, false, false);

        assertThat(rota).isEqualTo(RotaEmissaoDevolucao.NF_SERIE_2_SIMPLIFICADA);
    }
}
