package br.com.fastshop.gan.listacasamento.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/** Valida as regras de cadastro de {@code CadNovaLst()}. */
class CriacaoListaCasamentoServiceTest {

    private final CriacaoListaCasamentoService service = new CriacaoListaCasamentoService();

    @Test
    void cadastroValidoNaoLancaExcecao() {
        service.validarCadastro("111", "222", false, false, LocalDate.now().plusDays(30), 120);
    }

    @Test
    void cpfNoivoIgualAoDaNoivaLancaExcecao() {
        assertThatThrownBy(() -> service.validarCadastro("111", "111", false, false, LocalDate.now().plusDays(30), 120))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("Cpf do Noivo igual ao da Noiva");
    }

    @Test
    void cpfDoNoivoComListaAbertaLancaExcecao() {
        assertThatThrownBy(() -> service.validarCadastro("111", "222", true, false, LocalDate.now().plusDays(30), 120))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("111")
                .hasMessageContaining("lista em aberto");
    }

    @Test
    void cpfDaNoivaComListaAbertaLancaExcecao() {
        assertThatThrownBy(() -> service.validarCadastro("111", "222", false, true, LocalDate.now().plusDays(30), 120))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("222");
    }

    @Test
    void dataCasamentoHojeNaoEValida() {
        assertThatThrownBy(() -> service.validarDataCasamento(LocalDate.now(), 120))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void dataCasamentoPassadaNaoEValida() {
        assertThatThrownBy(() -> service.validarDataCasamento(LocalDate.now().minusDays(1), 120))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void dataCasamentoAlemDoLimiteLancaExcecao() {
        assertThatThrownBy(() -> service.validarDataCasamento(LocalDate.now().plusDays(121), 120))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void dataCasamentoExatamenteNoLimiteEValida() {
        service.validarDataCasamento(LocalDate.now().plusDays(120), 120);
    }

    @Test
    void dataEncerramentoESempreDezDiasAposOCasamento() {
        LocalDate casamento = LocalDate.of(2026, 6, 15);

        assertThat(service.calcularDataEncerramento(casamento)).isEqualTo(LocalDate.of(2026, 6, 25));
    }
}
