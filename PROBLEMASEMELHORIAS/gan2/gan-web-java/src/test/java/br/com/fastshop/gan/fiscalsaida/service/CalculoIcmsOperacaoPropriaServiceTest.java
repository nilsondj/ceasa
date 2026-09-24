package br.com.fastshop.gan.fiscalsaida.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.fiscalsaida.domain.ResultadoIcmsOperacaoPropria;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Valida a base/valor de ICMS da operação própria e o reaproveitamento em devoluções. */
class CalculoIcmsOperacaoPropriaServiceTest {

    private CalculoIcmsOperacaoPropriaService service;

    @BeforeEach
    void setUp() {
        service = new CalculoIcmsOperacaoPropriaService(new ArredondamentoFiscalService());
    }

    @Test
    void calculoBasicoSemIpiNaBase() {
        ResultadoIcmsOperacaoPropria resultado = service.calcular(new BigDecimal("1000"), BigDecimal.ZERO,
                new BigDecimal("100"), new BigDecimal("18"), BigDecimal.ONE, false, BigDecimal.ZERO);

        assertThat(resultado.baseIcms()).isEqualByComparingTo("1000.00");
        assertThat(resultado.valorIcms()).isEqualByComparingTo("180.00");
        assertThat(resultado.baseIcmsFrete()).isEqualByComparingTo("100.00");
        assertThat(resultado.valorIcmsFrete()).isEqualByComparingTo("18.00");
    }

    @Test
    void pessoaFisicaIncluiIpiNaBaseDoIcms() {
        ResultadoIcmsOperacaoPropria resultado = service.calcular(new BigDecimal("1000"), BigDecimal.ZERO,
                BigDecimal.ZERO, new BigDecimal("18"), BigDecimal.ONE, true, new BigDecimal("10"));

        assertThat(resultado.baseIcms()).isEqualByComparingTo("1100.00");
        assertThat(resultado.valorIcms()).isEqualByComparingTo("198.00");
    }

    @Test
    void aliquotaZeroZeraTudo() {
        ResultadoIcmsOperacaoPropria resultado = service.calcular(new BigDecimal("1000"), BigDecimal.ZERO,
                new BigDecimal("100"), BigDecimal.ZERO, BigDecimal.ONE, false, BigDecimal.ZERO);

        assertThat(resultado.baseIcms()).isEqualByComparingTo("0");
        assertThat(resultado.valorIcms()).isEqualByComparingTo("0");
    }

    @Test
    void truncamentoNaoArredondaParaCima() {
        // base=100, aliquota=18.33 -> 18.33 -> valor = 18.3300 trunca para 18.33 (sem surpresa aqui);
        // usa aliquota que gera terceira casa para provar truncamento: 33.333/100*100=33.333 -> trunca 33.33
        ResultadoIcmsOperacaoPropria resultado = service.calcular(new BigDecimal("100"), BigDecimal.ZERO,
                BigDecimal.ZERO, new BigDecimal("33.335"), BigDecimal.ONE, false, BigDecimal.ZERO);

        assertThat(resultado.valorIcms()).isEqualByComparingTo("33.33");
    }

    @Test
    void devolucaoIntegralReplicaValorOriginalSemProporcionalizar() {
        ResultadoIcmsOperacaoPropria resultado = service.calcularParaDevolucao(new BigDecimal("100"),
                new BigDecimal("20"), new BigDecimal("10"), new BigDecimal("3"), true, false);

        assertThat(resultado.valorIcms()).isEqualByComparingTo("100");
        assertThat(resultado.valorIcmsFrete()).isEqualByComparingTo("20");
    }

    @Test
    void devolucaoParcialProporcionalizaPelaQuantidade() {
        ResultadoIcmsOperacaoPropria resultado = service.calcularParaDevolucao(new BigDecimal("100"),
                new BigDecimal("20"), new BigDecimal("10"), new BigDecimal("3"), false, false);

        assertThat(resultado.valorIcms()).isEqualByComparingTo("30");
        assertThat(resultado.valorIcmsFrete()).isEqualByComparingTo("6");
    }

    @Test
    void devolucaoComRegraSemFreteNoIcmsZeraOIcmsDeFrete() {
        ResultadoIcmsOperacaoPropria resultado = service.calcularParaDevolucao(new BigDecimal("100"),
                new BigDecimal("20"), new BigDecimal("10"), new BigDecimal("3"), false, true);

        assertThat(resultado.valorIcmsFrete()).isEqualByComparingTo("0");
    }

    @Test
    void reducaoAtivoUsadoParaibaSubtraiPercentualDaBase() {
        BigDecimal resultado = service.aplicarReducaoAtivoUsadoParaiba(new BigDecimal("1000"), new BigDecimal("20"));

        assertThat(resultado).isEqualByComparingTo("800");
    }
}
