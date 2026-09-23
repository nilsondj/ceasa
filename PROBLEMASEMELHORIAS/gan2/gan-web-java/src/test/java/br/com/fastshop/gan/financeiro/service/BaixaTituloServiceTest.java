package br.com.fastshop.gan.financeiro.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.financeiro.domain.ResultadoBaixaManual;
import br.com.fastshop.gan.financeiro.domain.TituloReceber;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Valida a baixa manual de caixa — equivalente a {@code cxb_cr_Baixar} (`ganlib2.prg:43429-43494`).
 */
class BaixaTituloServiceTest {

    private final BaixaTituloService service = new BaixaTituloService();
    private TituloReceber titulo;

    @BeforeEach
    void setUp() {
        titulo = new TituloReceber();
        titulo.setValor(new BigDecimal("100.00"));
        titulo.setJuros(BigDecimal.ZERO);
        titulo.setDesconto(BigDecimal.ZERO);
        titulo.setValorPago(BigDecimal.ZERO);
        titulo.setEncargoCobrado(BigDecimal.ZERO);
        titulo.setEncargoPago(BigDecimal.ZERO);
        titulo.setDataEmissao(LocalDate.of(2026, 1, 1));
        titulo.setDataVencimento(LocalDate.of(2026, 1, 15));
    }

    @Test
    void pagamentoExatoQuitaTotalmenteSemTroco() {
        ResultadoBaixaManual resultado = service.baixar(
                titulo, new BigDecimal("100.00"), LocalDate.of(2026, 1, 10), "01", "Mv.CX.", "operador");

        assertThat(resultado.baixaTotal()).isTrue();
        assertThat(resultado.troco()).isEqualByComparingTo("0.00");
        assertThat(titulo.isBaixado()).isTrue();
        assertThat(titulo.getValorPago()).isEqualByComparingTo("100.00");
        assertThat(titulo.getDataBaixa()).isEqualTo(LocalDate.of(2026, 1, 10));
    }

    @Test
    void pagamentoAMaisGeraTroco() {
        ResultadoBaixaManual resultado = service.baixar(
                titulo, new BigDecimal("150.00"), LocalDate.of(2026, 1, 10), "01", "Mv.CX.", "operador");

        assertThat(resultado.baixaTotal()).isTrue();
        assertThat(resultado.troco()).isEqualByComparingTo("50.00");
        assertThat(titulo.isBaixado()).isTrue();
    }

    @Test
    void pagamentoParcialNaoQuitaENaoGeraTroco() {
        ResultadoBaixaManual resultado = service.baixar(
                titulo, new BigDecimal("40.00"), LocalDate.of(2026, 1, 10), "01", "Mv.CX.", "operador");

        assertThat(resultado.baixaTotal()).isFalse();
        assertThat(resultado.troco()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(titulo.isBaixado()).isFalse();
        assertThat(titulo.getValorPago()).isEqualByComparingTo("40.00");
    }

    @Test
    void pagamentoParcialCobrePrimeiroOEncargoPendente() {
        titulo.setEncargoCobrado(new BigDecimal("10.00"));

        service.baixar(titulo, new BigDecimal("15.00"), LocalDate.of(2026, 1, 10), "01", "Mv.CX.", "operador");

        assertThat(titulo.getEncargoPago()).isEqualByComparingTo("10.00");
        assertThat(titulo.getValorPago()).isEqualByComparingTo("5.00");
        assertThat(titulo.isBaixado()).isFalse();
    }

    @Test
    void valorAplicadoNaoPositivoLancaExcecao() {
        assertThatThrownBy(() -> service.baixar(titulo, BigDecimal.ZERO, null, "01", "Mv.CX.", "operador"))
                .isInstanceOf(RegraNegocioException.class);
        assertThatThrownBy(() -> service.baixar(titulo, new BigDecimal("-10"), null, "01", "Mv.CX.", "operador"))
                .isInstanceOf(RegraNegocioException.class);
    }
}
