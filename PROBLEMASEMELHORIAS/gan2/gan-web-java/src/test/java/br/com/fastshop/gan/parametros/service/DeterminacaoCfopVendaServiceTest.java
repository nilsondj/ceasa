package br.com.fastshop.gan.parametros.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.comissoes.service.ReguaService;
import br.com.fastshop.gan.parametros.domain.ContextoCfopVenda;
import br.com.fastshop.gan.parametros.domain.ResultadoCfop;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Valida a determinação de CFOP de venda — equivalente a {@code acfop()}. */
class DeterminacaoCfopVendaServiceTest {

    private ReguaService regua;
    private DeterminacaoCfopVendaService service;

    @BeforeEach
    void setUp() {
        regua = mock(ReguaService.class);
        service = new DeterminacaoCfopVendaService(regua);
    }

    private ContextoCfopVenda contexto(String ufFilial, String ufCliente, boolean contribuinte, String tipoMovimento,
                                        boolean st, boolean convenio) {
        return new ContextoCfopVenda(ufFilial, ufCliente, "3550308", contribuinte, tipoMovimento, st, convenio, "01");
    }

    @Test
    void interestadualZonaFrancaDeManausComContribuinte() {
        when(regua.contemValor("_zfmalc", "3550308")).thenReturn(true);

        ResultadoCfop resultado = service.determinar(contexto("SP", "AM", true, "VM", false, false));

        assertThat(resultado.cfop()).isEqualTo("6110");
    }

    @Test
    void interestadualNaoContribuinteUsaCfopFixo() {
        ResultadoCfop resultado = service.determinar(contexto("SP", "RJ", false, "VM", true, true));

        assertThat(resultado.cfop()).isEqualTo("6108");
    }

    @Test
    void interestadualContribuinteVendaComSubstituicaoEConvenioUsa6403() {
        ResultadoCfop resultado = service.determinar(contexto("SP", "RJ", true, "VM", true, true));

        assertThat(resultado.cfop()).isEqualTo("6403");
    }

    @Test
    void interestadualContribuinteSemConvenioUsa6102() {
        ResultadoCfop resultado = service.determinar(contexto("SP", "RJ", true, "VM", true, false));

        assertThat(resultado.cfop()).isEqualTo("6102");
    }

    @Test
    void internaComSubstituicaoTributariaUsa5405() {
        ResultadoCfop resultado = service.determinar(contexto("SP", "SP", true, "VM", true, false));

        assertThat(resultado.cfop()).isEqualTo("5405");
    }

    @Test
    void internaSemSubstituicaoUsa5102PorPadrao() {
        ResultadoCfop resultado = service.determinar(contexto("SP", "SP", true, "VM", false, false));

        assertThat(resultado.cfop()).isEqualTo("5102");
    }

    @Test
    void internaSemSubstituicaoComBgs2022NaFilial01Usa5104() {
        when(regua.contemValor("_BGS2022", "SIM")).thenReturn(true);

        ResultadoCfop resultado = service.determinar(contexto("SP", "SP", true, "VM", false, false));

        assertThat(resultado.cfop()).isEqualTo("5104");
    }
}
