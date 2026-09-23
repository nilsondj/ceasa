package br.com.fastshop.gan.comissoes.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.comissoes.domain.ContextoComissaoServico;
import br.com.fastshop.gan.comissoes.domain.ResultadoComissaoServico;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Valida a cascata de decisão {@code ComisProd()} — ordem das regras e uso de valores fixos
 * configuráveis vs. régua. Ver docs-claude/business-rules/05b-comissao-regua-extrato.md, seção
 * "Tabela de comissão de serviço por tipo (ComisProd)".
 */
class ComisProdServiceTest {

    private ReguaService regua;
    private ComisProdService service;

    @BeforeEach
    void setUp() {
        regua = mock(ReguaService.class);
        service = new ComisProdService(
                regua,
                new BigDecimal("1.5"),
                new BigDecimal("6"),
                new BigDecimal("6"),
                new BigDecimal("100"),
                LocalDate.of(2010, 1, 1),
                new BigDecimal("3"),
                new BigDecimal("3"),
                new BigDecimal("5"),
                new BigDecimal("8"));
    }

    private ContextoComissaoServico contexto(String codigo, BigDecimal valor) {
        return new ContextoComissaoServico(codigo, valor, LocalDate.of(2026, 1, 1), "01",
                false, null, false, null, false, null);
    }

    @Test
    void vendedorM1TemPrioridadeMaxima() {
        ContextoComissaoServico ctx = new ContextoComissaoServico("QQ123", new BigDecimal("200"),
                LocalDate.of(2026, 1, 1), "01", false, null, true, new BigDecimal("7"), false, null);

        ResultadoComissaoServico resultado = service.calcular(ctx);

        assertThat(resultado.regra()).isEqualTo("M1");
        assertThat(resultado.percentual()).isEqualByComparingTo("7");
        assertThat(resultado.valorComissao()).isEqualByComparingTo("14.00");
    }

    @Test
    void prefixoDeAutomacaoUsaPercentualFixo1e5PorCento() {
        when(regua.prefixoNaRegua("_srv_automacao", "GZ001")).thenReturn(true);

        ResultadoComissaoServico resultado = service.calcular(contexto("GZ001", new BigDecimal("200")));

        assertThat(resultado.regra()).isEqualTo("SRV_AUTOMACAO");
        assertThat(resultado.percentual()).isEqualByComparingTo("1.5");
        assertThat(resultado.valorComissao()).isEqualByComparingTo("3.00");
    }

    @Test
    void prefixoGiarUsaPercentualDaRegua() {
        when(regua.valorNumericoUnico("_COMISGIAR")).thenReturn(new BigDecimal("4"));

        ResultadoComissaoServico resultado = service.calcular(contexto("GIAR0001", new BigDecimal("500")));

        assertThat(resultado.regra()).isEqualTo("GIAR");
        assertThat(resultado.valorComissao()).isEqualByComparingTo("20.00");
    }

    @Test
    void prefixoGiarComConjuntoUsaBaseIndividualizada() {
        when(regua.valorNumericoUnico("_COMISGIAR")).thenReturn(new BigDecimal("4"));
        ContextoComissaoServico ctx = new ContextoComissaoServico("GIAR0001", new BigDecimal("500"),
                LocalDate.of(2026, 1, 1), "01", true, new BigDecimal("300"), false, null, false, null);

        ResultadoComissaoServico resultado = service.calcular(ctx);

        // base do conjunto (300), não o valor total da nota (500)
        assertThat(resultado.valorComissao()).isEqualByComparingTo("12.00");
    }

    @Test
    void comissaoMistaTemPrioridadeSobreInstalacaoEGarantia() {
        ContextoComissaoServico ctx = new ContextoComissaoServico("IN001", new BigDecimal("300"),
                LocalDate.of(2026, 1, 1), "01", false, null, false, null, true, new BigDecimal("3"));

        ResultadoComissaoServico resultado = service.calcular(ctx);

        assertThat(resultado.regra()).isEqualTo("COMISSAO_MISTA");
        assertThat(resultado.valorComissao()).isEqualByComparingTo("9.00");
    }

    @Test
    void instalacaoUsaPercentualDaRegua() {
        when(regua.prefixoNaRegua("_INSTALACAO", "IN001")).thenReturn(true);
        when(regua.valorNumericoUnico("_COMISINT")).thenReturn(new BigDecimal("8"));

        ResultadoComissaoServico resultado = service.calcular(contexto("IN001", new BigDecimal("300")));

        assertThat(resultado.regra()).isEqualTo("INSTALACAO");
        assertThat(resultado.valorComissao()).isEqualByComparingTo("24.00");
    }

    @Test
    void garantiaAbaixoDoLimiteUsaValorMinimoFixo() {
        when(regua.prefixoNaRegua("_garantia", "GX001")).thenReturn(true);

        ResultadoComissaoServico resultado = service.calcular(contexto("GX001", new BigDecimal("50")));

        assertThat(resultado.regra()).isEqualTo("GARANTIA");
        assertThat(resultado.percentual()).isNull();
        assertThat(resultado.valorComissao()).isEqualByComparingTo("6");
    }

    @Test
    void garantiaAcimaDoLimiteUsaPercentualFixo() {
        when(regua.prefixoNaRegua("_garantia", "GX001")).thenReturn(true);

        ResultadoComissaoServico resultado = service.calcular(contexto("GX001", new BigDecimal("200")));

        assertThat(resultado.regra()).isEqualTo("GARANTIA");
        assertThat(resultado.percentual()).isEqualByComparingTo("6");
        assertThat(resultado.valorComissao()).isEqualByComparingTo("12.00");
    }

    @Test
    void seguroAntesDoCorteUsaRegraLegadaIndependenteDeTabela() {
        when(regua.prefixoNaRegua("_seguro", "GS001")).thenReturn(true);
        ContextoComissaoServico ctx = new ContextoComissaoServico("GS001", new BigDecimal("50"),
                LocalDate.of(2005, 1, 1), "01", false, null, false, null, false, null);

        ResultadoComissaoServico resultado = service.calcular(ctx);

        assertThat(resultado.regra()).isEqualTo("SEGURO_LEGADO");
        assertThat(resultado.valorComissao()).isEqualByComparingTo("3");
    }

    @Test
    void seguroDepoisDoCorteEmTabelaDeExcecaoMantemRegraLegada() {
        when(regua.prefixoNaRegua("_seguro", "GS001")).thenReturn(true);
        when(regua.contemValor("_TAB_EXC_COMIS_SEG", "92")).thenReturn(true);
        ContextoComissaoServico ctx = new ContextoComissaoServico("GS001", new BigDecimal("200"),
                LocalDate.of(2026, 1, 1), "92", false, null, false, null, false, null);

        ResultadoComissaoServico resultado = service.calcular(ctx);

        assertThat(resultado.regra()).isEqualTo("SEGURO_LEGADO");
        assertThat(resultado.valorComissao()).isEqualByComparingTo("6.00"); // 3% de 200
    }

    @Test
    void seguroDepoisDoCorteForaDaExcecaoUsaValoresParametrizadosComPisoMinimo() {
        when(regua.prefixoNaRegua("_seguro", "GS001")).thenReturn(true);
        when(regua.contemValor("_TAB_EXC_COMIS_SEG", "01")).thenReturn(false);
        when(regua.valorNumericoUnico("_VL_MIN_COMIS_SEG")).thenReturn(new BigDecimal("5"));
        when(regua.valorNumericoUnico("_PORC_COMIS_SEG")).thenReturn(new BigDecimal("2"));
        // 2% de 100 = 2.00, abaixo do piso de 5 -> usa o piso
        ContextoComissaoServico ctx = new ContextoComissaoServico("GS001", new BigDecimal("100"),
                LocalDate.of(2026, 1, 1), "01", false, null, false, null, false, null);

        ResultadoComissaoServico resultado = service.calcular(ctx);

        assertThat(resultado.regra()).isEqualTo("SEGURO_NOVA_SEGURADORA");
        assertThat(resultado.valorComissao()).isEqualByComparingTo("5");
    }

    @Test
    void comboUsaValorFixo() {
        when(regua.prefixoNaRegua("_combo", "CB001")).thenReturn(true);

        ResultadoComissaoServico resultado = service.calcular(contexto("CB001", new BigDecimal("999")));

        assertThat(resultado.regra()).isEqualTo("COMBO");
        assertThat(resultado.valorComissao()).isEqualByComparingTo("5");
    }

    @Test
    void nioUsaPercentualDaRegua() {
        when(regua.prefixoNaRegua("_nio", "NI001")).thenReturn(true);
        when(regua.valorNumericoUnico("_comis_nio")).thenReturn(new BigDecimal("10"));

        ResultadoComissaoServico resultado = service.calcular(contexto("NI001", new BigDecimal("100")));

        assertThat(resultado.regra()).isEqualTo("NIO");
        assertThat(resultado.valorComissao()).isEqualByComparingTo("10.00");
    }

    @Test
    void suporteDigitalUsaPercentualDaRegua() {
        when(regua.prefixoNaRegua("_SUPORTEDIG", "SD001")).thenReturn(true);
        when(regua.valorNumericoUnico("_comis_SupDig")).thenReturn(new BigDecimal("1"));

        ResultadoComissaoServico resultado = service.calcular(contexto("SD001", new BigDecimal("100")));

        assertThat(resultado.regra()).isEqualTo("SUPORTE_DIGITAL");
        assertThat(resultado.valorComissao()).isEqualByComparingTo("1.00");
    }

    @Test
    void prefixoGkUsaPercentualDaReguaPosa() {
        when(regua.valorNumericoUnico("_comis_posa")).thenReturn(new BigDecimal("2"));

        ResultadoComissaoServico resultado = service.calcular(contexto("GK00123", new BigDecimal("100")));

        assertThat(resultado.regra()).isEqualTo("POSA");
        assertThat(resultado.valorComissao()).isEqualByComparingTo("2.00");
    }

    @Test
    void nenhumaRegraAplicavelUsaValorFixoDefault() {
        ResultadoComissaoServico resultado = service.calcular(contexto("XX999", new BigDecimal("100")));

        assertThat(resultado.regra()).isEqualTo("DEFAULT");
        assertThat(resultado.percentual()).isNull();
        assertThat(resultado.valorComissao()).isEqualByComparingTo("8");
    }
}
