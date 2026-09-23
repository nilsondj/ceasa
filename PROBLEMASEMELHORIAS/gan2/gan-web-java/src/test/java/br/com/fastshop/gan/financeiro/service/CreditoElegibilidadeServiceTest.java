package br.com.fastshop.gan.financeiro.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.comissoes.service.ReguaService;
import br.com.fastshop.gan.financeiro.domain.TituloReceber;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Valida o critério central de "crédito elegível a liberação" — ver
 * docs-claude/business-rules/07a-contas-receber-liberacao-credito.md.
 */
class CreditoElegibilidadeServiceTest {

    private ReguaService regua;
    private CreditoElegibilidadeService service;

    @BeforeEach
    void setUp() {
        regua = mock(ReguaService.class);
        service = new CreditoElegibilidadeService(regua);
    }

    private TituloReceber titulo(BigDecimal valor, boolean baixado, String usuarioBaixa, String tipoDocumento) {
        TituloReceber titulo = new TituloReceber();
        titulo.setValor(valor);
        titulo.setBaixado(baixado);
        titulo.setUsuarioBaixa(usuarioBaixa);
        titulo.setTipoDocumento(tipoDocumento);
        titulo.setDataEmissao(LocalDate.now());
        titulo.setDataVencimento(LocalDate.now());
        return titulo;
    }

    @Test
    void valorPositivoNuncaEElegivel() {
        TituloReceber titulo = titulo(new BigDecimal("100"), false, null, "DV");

        assertThat(service.isElegivel(titulo)).isFalse();
    }

    @Test
    void tituloJaBaixadoNaoEElegivel() {
        TituloReceber titulo = titulo(new BigDecimal("-100"), true, null, "DV");

        assertThat(service.isElegivel(titulo)).isFalse();
    }

    @Test
    void tituloComUsuarioBaixaPreenchidoNaoEElegivel() {
        TituloReceber titulo = titulo(new BigDecimal("-100"), false, "site", "DV");

        assertThat(service.isElegivel(titulo)).isFalse();
    }

    @Test
    void tipoDocumentoNaReguaNotaDevCreditoEElegivel() {
        when(regua.contemValor("_NOTADEVCREDITO", "DV")).thenReturn(true);
        TituloReceber titulo = titulo(new BigDecimal("-100"), false, null, "DV");

        assertThat(service.isElegivel(titulo)).isTrue();
    }

    @Test
    void tipoDocumentoNaReguaServicosDevEElegivel() {
        when(regua.contemValor("_SERVICOSDEV", "SD")).thenReturn(true);
        TituloReceber titulo = titulo(new BigDecimal("-50"), false, null, "SD");

        assertThat(service.isElegivel(titulo)).isTrue();
    }

    @Test
    void tipoDocumentoNaReguaNfVendaCliEElegivel() {
        when(regua.contemValor("_NFVENDA_CLI", "N1")).thenReturn(true);
        TituloReceber titulo = titulo(new BigDecimal("-10"), false, null, "N1");

        assertThat(service.isElegivel(titulo)).isTrue();
    }

    @Test
    void tipoDocumentoForaDeQualquerReguaNaoEElegivel() {
        TituloReceber titulo = titulo(new BigDecimal("-10"), false, null, "XX");

        assertThat(service.isElegivel(titulo)).isFalse();
    }
}
