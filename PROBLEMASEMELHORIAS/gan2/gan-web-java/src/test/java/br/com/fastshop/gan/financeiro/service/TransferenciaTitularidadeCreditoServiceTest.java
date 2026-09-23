package br.com.fastshop.gan.financeiro.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.financeiro.domain.AlcadaCredito;
import br.com.fastshop.gan.financeiro.domain.TituloReceber;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Valida a transferência de titularidade de crédito — equivalente a {@code movcredito.prg}, com a
 * correção deliberada de exigir alçada (achado 🔴 da Fase 2).
 */
class TransferenciaTitularidadeCreditoServiceTest {

    private AlcadaCreditoService alcadaService;
    private TransferenciaTitularidadeCreditoService service;
    private TituloReceber titulo;
    private AlcadaCredito alcadaComAcesso;

    @BeforeEach
    void setUp() {
        alcadaService = mock(AlcadaCreditoService.class);
        service = new TransferenciaTitularidadeCreditoService(alcadaService);

        titulo = new TituloReceber();
        titulo.setTipoDocumento("DV");
        titulo.setCodigoCliente("100");
        titulo.setTabela("91");
        titulo.setValor(new BigDecimal("-100"));
        titulo.setValorPago(BigDecimal.ZERO);
        titulo.setDataEmissao(LocalDate.now());
        titulo.setDataVencimento(LocalDate.now());

        alcadaComAcesso = new AlcadaCredito(Set.of("91"), Set.of("01"));
    }

    @Test
    void transferenciaComSucessoAlteraCliente() {
        when(alcadaService.temAlcadaParaTabela(alcadaComAcesso, "91")).thenReturn(true);

        service.transferir(titulo, "100", "200", alcadaComAcesso);

        assertThat(titulo.getCodigoCliente()).isEqualTo("200");
    }

    @Test
    void tipoDocumentoInvalidoLancaExcecao() {
        titulo.setTipoDocumento("VM");

        assertThatThrownBy(() -> service.transferir(titulo, "100", "200", alcadaComAcesso))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("DV ou MD ou R2");
    }

    @Test
    void tituloJaBaixadoLancaExcecao() {
        titulo.setBaixado(true);

        assertThatThrownBy(() -> service.transferir(titulo, "100", "200", alcadaComAcesso))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("(baix)");
    }

    @Test
    void tituloComUsuarioBaixaPreenchidoLancaExcecao() {
        titulo.setUsuarioBaixa("site");

        assertThatThrownBy(() -> service.transferir(titulo, "100", "200", alcadaComAcesso))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("(user)");
    }

    @Test
    void tituloComValorPagoLancaExcecao() {
        titulo.setValorPago(new BigDecimal("10"));

        assertThatThrownBy(() -> service.transferir(titulo, "100", "200", alcadaComAcesso))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("(valpg)");
    }

    @Test
    void tituloComDataPagamentoLancaExcecao() {
        titulo.setDataPagamento(LocalDate.now());

        assertThatThrownBy(() -> service.transferir(titulo, "100", "200", alcadaComAcesso))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("(dtpgto)");
    }

    @Test
    void clienteInformadoDivergenteLancaExcecao() {
        assertThatThrownBy(() -> service.transferir(titulo, "999", "200", alcadaComAcesso))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("difere do Cliente da Nota");
    }

    @Test
    void semAlcadaParaTabelaLancaExcecao() {
        AlcadaCredito semAcesso = new AlcadaCredito(Set.of("92"), Set.of("01"));
        when(alcadaService.temAlcadaParaTabela(semAcesso, "91")).thenReturn(false);

        assertThatThrownBy(() -> service.transferir(titulo, "100", "200", semAcesso))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("alcada");
    }
}
