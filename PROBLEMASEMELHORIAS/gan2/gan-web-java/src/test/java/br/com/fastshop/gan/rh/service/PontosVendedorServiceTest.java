package br.com.fastshop.gan.rh.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.rh.domain.SaldoPontosVendedor;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Valida a unificação dos dois caminhos legados de débito de pontos (Caminho A com gate falho via
 * "sobra" de HPGNATAL, Caminho B {@code AtuMatchPoint} sem gate algum) num único método sempre
 * validado — ver correção deliberada na Javadoc de {@link PontosVendedorService}.
 */
class PontosVendedorServiceTest {

    private PontosVendedorService service;
    private SaldoPontosVendedor saldo;

    @BeforeEach
    void setUp() {
        service = new PontosVendedorService();
        saldo = new SaldoPontosVendedor("V001");
    }

    @Test
    void lancarGanhoSomaAoTotalGanho() {
        service.lancarGanho(saldo, new BigDecimal("100"));
        service.lancarGanho(saldo, new BigDecimal("50"));

        assertThat(saldo.getTotalGanho()).isEqualByComparingTo("150");
        assertThat(saldo.saldoDisponivel()).isEqualByComparingTo("150");
    }

    @Test
    void lancarGanhoComQuantidadeNaoPositivaLancaExcecao() {
        assertThatThrownBy(() -> service.lancarGanho(saldo, BigDecimal.ZERO))
                .isInstanceOf(RegraNegocioException.class);
        assertThatThrownBy(() -> service.lancarGanho(saldo, new BigDecimal("-10")))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void debitarPontosComSaldoSuficienteAtualizaTotalUsado() {
        service.lancarGanho(saldo, new BigDecimal("100"));

        service.debitarPontos(saldo, new BigDecimal("40"));

        assertThat(saldo.getTotalUsado()).isEqualByComparingTo("40");
        assertThat(saldo.saldoDisponivel()).isEqualByComparingTo("60");
    }

    @Test
    void debitarPontosComSaldoInsuficienteLancaExcecaoENaoAlteraSaldo() {
        service.lancarGanho(saldo, new BigDecimal("30"));

        assertThatThrownBy(() -> service.debitarPontos(saldo, new BigDecimal("31")))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("saldo de pontos do vendedor");
        assertThat(saldo.getTotalUsado()).isEqualByComparingTo("0");
    }

    @Test
    void debitarPontosSemNenhumGanhoAnteriorLancaExcecao() {
        assertThatThrownBy(() -> service.debitarPontos(saldo, new BigDecimal("1")))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void debitarPontosComValorNaoPositivoLancaExcecao() {
        assertThatThrownBy(() -> service.debitarPontos(saldo, BigDecimal.ZERO))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void baixarManualmenteDelegaParaDebitarPontosComAMesmaValidacaoDeSaldo() {
        service.lancarGanho(saldo, new BigDecimal("20"));

        service.baixarManualmente(saldo, new BigDecimal("20"));
        assertThat(saldo.saldoDisponivel()).isEqualByComparingTo("0");

        assertThatThrownBy(() -> service.baixarManualmente(saldo, new BigDecimal("1")))
                .isInstanceOf(RegraNegocioException.class);
    }
}
