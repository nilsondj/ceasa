package br.com.fastshop.gan.fiscalsaida.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.fastshop.gan.cadastros.domain.TipoPessoa;
import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.fiscalsaida.domain.CanalEmissaoFiscal;
import br.com.fastshop.gan.fiscalsaida.domain.ContextoDecisaoCanal;
import br.com.fastshop.gan.fiscalsaida.domain.ResultadoDecisaoCanal;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/** Valida {@code Gera_PKNota_Cx}/{@code DeveEmitirNFe}/{@code PodeEmitirCupom}. */
class DecisaoCanalEmissaoServiceTest {

    private final DecisaoCanalEmissaoService service = new DecisaoCanalEmissaoService(
            new BigDecimal("10000"), new BigDecimal("10000"), new BigDecimal("10000"), new BigDecimal("10000"));

    private ContextoDecisaoCanal contextoBase(TipoPessoa tipoPessoa, BigDecimal valor) {
        return new ContextoDecisaoCanal(tipoPessoa,
                /* filialTemNfce */ true, /* filialTemSat */ true, /* filialTemMfe */ true,
                /* filialTemEcfLegado */ true, /* mfeEmContingencia */ false, /* filialCdComBalcao */ false,
                /* contribuinte */ true, /* pafForcado */ false, /* filialUltraFastSemPdvFiscal */ false,
                /* filialEcommerce */ false, /* condicaoPagamentoVlOuBb */ false,
                /* filialCdComEntregaFutura */ false, /* celularPosPagoVinculado */ false,
                /* cpfCnpjIdentificado */ true, /* filialSaoPaulo */ false, valor);
    }

    @Test
    void pessoaJuridicaSempreEmiteNotaCompleta() {
        ResultadoDecisaoCanal resultado = service.decidir(contextoBase(TipoPessoa.JURIDICA, new BigDecimal("50")));

        assertThat(resultado.canal()).isEqualTo(CanalEmissaoFiscal.NFE_COMPLETA);
        assertThat(resultado.motivoNfeCompletaForcada()).isNotNull();
    }

    @Test
    void pessoaFisicaDentroDoLimiteEmiteNfce() {
        ResultadoDecisaoCanal resultado = service.decidir(contextoBase(TipoPessoa.FISICA, new BigDecimal("50")));

        assertThat(resultado.canal()).isEqualTo(CanalEmissaoFiscal.NFCE);
        assertThat(resultado.motivoNfeCompletaForcada()).isNull();
    }

    @Test
    void filialCdComBalcaoEPessoaFisicaEmiteNotaCompleta() {
        ContextoDecisaoCanal ctx = new ContextoDecisaoCanal(TipoPessoa.FISICA, true, true, true, true, false,
                true, true, false, false, false, false, false, false, true, false, new BigDecimal("50"));

        ResultadoDecisaoCanal resultado = service.decidir(ctx);

        assertThat(resultado.canal()).isEqualTo(CanalEmissaoFiscal.NFE_COMPLETA);
    }

    @Test
    void celularPosPagoVinculadoForcaNotaCompleta() {
        ContextoDecisaoCanal ctx = new ContextoDecisaoCanal(TipoPessoa.FISICA, true, true, true, true, false,
                false, true, false, false, false, false, false, true, true, false, new BigDecimal("50"));

        ResultadoDecisaoCanal resultado = service.decidir(ctx);

        assertThat(resultado.canal()).isEqualTo(CanalEmissaoFiscal.NFE_COMPLETA);
    }

    @Test
    void mfeEmContingenciaEmiteNfceEmVezDeMfe() {
        ContextoDecisaoCanal ctx = new ContextoDecisaoCanal(TipoPessoa.FISICA, false, false, true, true, true,
                false, true, false, false, false, false, false, false, true, false, new BigDecimal("50"));

        ResultadoDecisaoCanal resultado = service.decidir(ctx);

        assertThat(resultado.canal()).isEqualTo(CanalEmissaoFiscal.NFCE);
    }

    @Test
    void nfceSemIdentificacaoAcimaDoLimiteLancaExcecao() {
        ContextoDecisaoCanal ctx = new ContextoDecisaoCanal(TipoPessoa.FISICA, true, true, true, true, false,
                false, true, false, false, false, false, false, false, false, false, new BigDecimal("10001"));

        assertThatThrownBy(() -> service.decidir(ctx))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("Consumidor nao identificado");
    }

    @Test
    void nfceComIdentificacaoAcimaDoLimiteLancaExcecao() {
        ContextoDecisaoCanal ctx = new ContextoDecisaoCanal(TipoPessoa.FISICA, true, true, true, true, false,
                false, true, false, false, false, false, false, false, true, false, new BigDecimal("10001"));

        assertThatThrownBy(() -> service.decidir(ctx))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void semNenhumCanalAtivoEmiteNotaCompleta() {
        ContextoDecisaoCanal ctx = new ContextoDecisaoCanal(TipoPessoa.FISICA, false, false, false, false, false,
                false, true, false, false, false, false, false, false, true, false, new BigDecimal("50"));

        ResultadoDecisaoCanal resultado = service.decidir(ctx);

        assertThat(resultado.canal()).isEqualTo(CanalEmissaoFiscal.NFE_COMPLETA);
    }
}
