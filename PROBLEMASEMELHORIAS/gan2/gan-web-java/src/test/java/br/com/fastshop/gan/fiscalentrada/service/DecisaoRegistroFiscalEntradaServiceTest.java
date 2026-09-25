package br.com.fastshop.gan.fiscalentrada.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.fiscalentrada.domain.OrigemEntradaFiscal;
import br.com.fastshop.gan.fiscalentrada.domain.TipoRegistroEntrada;
import org.junit.jupiter.api.Test;

/** Valida a decisão ERECOMP vs EREMAT_CP por origem/fluxo de entrada. */
class DecisaoRegistroFiscalEntradaServiceTest {

    private final DecisaoRegistroFiscalEntradaService service = new DecisaoRegistroFiscalEntradaService();

    @Test
    void fluxoPadraoDeCompraDevolucaoMovimentaEstoque() {
        assertThat(service.determinar(OrigemEntradaFiscal.FLUXO_PADRAO_COMPRA_DEVOLUCAO))
                .isEqualTo(TipoRegistroEntrada.ERECOMP);
    }

    @Test
    void todosOsSeisPontosDeReg_NF_Ent_LFGravamSoLivroFiscal() {
        assertThat(service.determinar(OrigemEntradaFiscal.MENU_MANUAL_LIVRO_FISCAL))
                .isEqualTo(TipoRegistroEntrada.EREMAT_CP);
        assertThat(service.determinar(OrigemEntradaFiscal.RETORNO_ARMAZEM)).isEqualTo(TipoRegistroEntrada.EREMAT_CP);
        assertThat(service.determinar(OrigemEntradaFiscal.FRETE_SEPARADO)).isEqualTo(TipoRegistroEntrada.EREMAT_CP);
        assertThat(service.determinar(OrigemEntradaFiscal.CONHECIMENTO_TRANSPORTE))
                .isEqualTo(TipoRegistroEntrada.EREMAT_CP);
        assertThat(service.determinar(OrigemEntradaFiscal.IMPORTACAO_XML_AUTOMATICA))
                .isEqualTo(TipoRegistroEntrada.EREMAT_CP);
        assertThat(service.determinar(OrigemEntradaFiscal.INTEGRACAO_TMS)).isEqualTo(TipoRegistroEntrada.EREMAT_CP);
    }
}
