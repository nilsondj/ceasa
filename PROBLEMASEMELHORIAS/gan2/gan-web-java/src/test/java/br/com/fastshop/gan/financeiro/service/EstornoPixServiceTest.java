package br.com.fastshop.gan.financeiro.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.financeiro.domain.TituloReceber;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Valida a baixa automática de estorno via PIX — equivalente a {@code baixaDevEstornoPix}
 * (`ganlib6.prg:20870-20927`).
 */
class EstornoPixServiceTest {

    private final EstornoPixService service = new EstornoPixService();
    private TituloReceber titulo;

    @BeforeEach
    void setUp() {
        titulo = new TituloReceber();
        titulo.setValor(new BigDecimal("-1000.00"));
        titulo.setValorPago(BigDecimal.ZERO);
        titulo.setDataEmissao(LocalDate.of(2026, 1, 1));
        titulo.setDataVencimento(LocalDate.of(2026, 1, 15));
    }

    @Test
    void estornoQueQuitaOCreditoMarcaBaixaTotal() {
        boolean total = service.aplicarEstorno(titulo, new BigDecimal("1000.00"));

        assertThat(total).isTrue();
        assertThat(titulo.isBaixado()).isTrue();
        assertThat(titulo.getUsuarioBaixa()).isEqualTo("FINANC.");
        assertThat(titulo.getDataBaixa()).isNotNull();
        assertThat(titulo.getInstrucao()).isEqualTo("Estorno Automatico");
        assertThat(titulo.getValorPago()).isEqualByComparingTo("-1000.00");
    }

    @Test
    void estornoParcialNaoBaixaEGravaDataDeEmissaoComoDataPagamento() {
        boolean total = service.aplicarEstorno(titulo, new BigDecimal("400.00"));

        assertThat(total).isFalse();
        assertThat(titulo.isBaixado()).isFalse();
        assertThat(titulo.getValorPago()).isEqualByComparingTo("-400.00");
        assertThat(titulo.getDataPagamento()).isEqualTo(LocalDate.of(2026, 1, 1));
        assertThat(titulo.getInstrucao()).isEqualTo("Estorno Automatico");
    }

    @Test
    void estornosAcumulativosPodemChegarABaixaTotal() {
        service.aplicarEstorno(titulo, new BigDecimal("600.00"));
        boolean total = service.aplicarEstorno(titulo, new BigDecimal("400.00"));

        assertThat(total).isTrue();
        assertThat(titulo.isBaixado()).isTrue();
    }

    @Test
    void tituloComValorNaoNegativoLancaExcecao() {
        titulo.setValor(new BigDecimal("100"));

        assertThatThrownBy(() -> service.aplicarEstorno(titulo, new BigDecimal("10")))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void valorEstornadoNaoPositivoLancaExcecao() {
        assertThatThrownBy(() -> service.aplicarEstorno(titulo, BigDecimal.ZERO))
                .isInstanceOf(RegraNegocioException.class);
        assertThatThrownBy(() -> service.aplicarEstorno(titulo, new BigDecimal("-1")))
                .isInstanceOf(RegraNegocioException.class);
    }
}
