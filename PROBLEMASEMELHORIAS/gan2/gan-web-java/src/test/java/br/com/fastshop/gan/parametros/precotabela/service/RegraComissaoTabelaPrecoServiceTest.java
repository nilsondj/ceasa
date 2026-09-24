package br.com.fastshop.gan.parametros.precotabela.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.comissoes.service.ComisProdService;
import br.com.fastshop.gan.comissoes.service.ReguaService;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Valida a cascata de comissão de {@code rtabelaE}: réguas de serviço, NIO/instalação fixa, e a matriz por tabela/linha. */
class RegraComissaoTabelaPrecoServiceTest {

    private ReguaService regua;
    private ComisProdService comisProdService;
    private RegraComissaoTabelaPrecoService service;

    @BeforeEach
    void setUp() {
        regua = mock(ReguaService.class);
        comisProdService = mock(ComisProdService.class);
        service = new RegraComissaoTabelaPrecoService(regua, comisProdService, new BigDecimal("5"));
    }

    private void semNenhumaRegua(String codigo) {
        when(regua.prefixoNaRegua(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.eq(codigo)))
                .thenReturn(false);
    }

    @Test
    void nioInstalacaoUsaCincoPorCentoFixo() {
        semNenhumaRegua("GI001");
        when(regua.prefixoNaRegua("_nio", "GI001")).thenReturn(true);

        BigDecimal resultado = service.calcular("GI001", "01", "00", "GI", new BigDecimal("100"), LocalDate.now());

        assertThat(resultado).isEqualByComparingTo("5");
    }

    @Test
    void nioComMarcadorCombatZeraComissao() {
        semNenhumaRegua("GI001COMBAT");
        when(regua.prefixoNaRegua("_instalacao", "GI001COMBAT")).thenReturn(true);

        BigDecimal resultado = service.calcular("GI001COMBAT", "01", "00", "GI", new BigDecimal("100"), LocalDate.now());

        assertThat(resultado).isEqualByComparingTo("0");
    }

    @Test
    void linhaAutomacaoAr() {
        semNenhumaRegua("PROD1");

        BigDecimal resultado = service.calcular("PROD1", "05", "00", "AR", new BigDecimal("100"), LocalDate.now());

        assertThat(resultado).isEqualByComparingTo("1.5");
    }

    @Test
    void tabelasZeroCincoSempre() {
        semNenhumaRegua("PROD1");

        assertThat(service.calcular("PROD1", "68", "00", "XX", BigDecimal.TEN, LocalDate.now())).isEqualByComparingTo("0.5");
        assertThat(service.calcular("PROD1", "LC", "00", "XX", BigDecimal.TEN, LocalDate.now())).isEqualByComparingTo("0.5");
    }

    @Test
    void tabela58ComFilial71DaMeioPorCentoSenaoZero() {
        semNenhumaRegua("PROD1");

        assertThat(service.calcular("PROD1", "58", "71", "XX", BigDecimal.TEN, LocalDate.now())).isEqualByComparingTo("0.5");
        assertThat(service.calcular("PROD1", "58", "00", "XX", BigDecimal.TEN, LocalDate.now())).isEqualByComparingTo("0");
    }

    @Test
    void produtoS800TresPorCento() {
        semNenhumaRegua("S800X");

        BigDecimal resultado = service.calcular("S800X", "05", "00", "XX", BigDecimal.TEN, LocalDate.now());

        assertThat(resultado).isEqualByComparingTo("3");
    }

    @Test
    void linhasElUtPrUmVirgulaSetentaECinco() {
        semNenhumaRegua("PROD1");

        BigDecimal resultado = service.calcular("PROD1", "05", "00", "EL", BigDecimal.TEN, LocalDate.now());

        assertThat(resultado).isEqualByComparingTo("1.75");
    }

    @Test
    void linhaM1DoisPorCento() {
        semNenhumaRegua("PROD1");

        BigDecimal resultado = service.calcular("PROD1", "05", "00", "M1", BigDecimal.TEN, LocalDate.now());

        assertThat(resultado).isEqualByComparingTo("2");
    }

    @Test
    void defaultUmPorCento() {
        semNenhumaRegua("PROD1");

        BigDecimal resultado = service.calcular("PROD1", "05", "00", "XX", BigDecimal.TEN, LocalDate.now());

        assertThat(resultado).isEqualByComparingTo("1");
    }
}
