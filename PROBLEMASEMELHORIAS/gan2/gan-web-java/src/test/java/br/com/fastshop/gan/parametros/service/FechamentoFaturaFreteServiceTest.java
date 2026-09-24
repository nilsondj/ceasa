package br.com.fastshop.gan.parametros.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/** Valida as validações de cabeçalho e a condição composta de somente-consulta de {@code trans1_1}. */
class FechamentoFaturaFreteServiceTest {

    private final FechamentoFaturaFreteService service = new FechamentoFaturaFreteService();

    @Test
    void dataVencimentoNulaLancaExcecao() {
        assertThatThrownBy(() -> service.validarDataVencimento(null, false))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void primeiraVezExigeDataFutura() {
        assertThatThrownBy(() -> service.validarDataVencimento(LocalDate.now(), false))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("futura");
    }

    @Test
    void primeiraVezComDataFuturaDentroDaJanelaPassa() {
        service.validarDataVencimento(LocalDate.now().plusDays(10), false);
    }

    @Test
    void primeiraVezComDataAlemDosLimiteDe31DiasLancaExcecao() {
        assertThatThrownBy(() -> service.validarDataVencimento(LocalDate.now().plusDays(40), false))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void reaberturaAceitaDataJaPassadaDesdeQueDentroDaJanela() {
        // ja preenchida: so exige nao-vazio e < hoje+31, nao exige > hoje
        service.validarDataVencimento(LocalDate.now().minusDays(5), true);
    }

    @Test
    void quantidadeConhecimentosZeroOuNegativaLancaExcecao() {
        assertThatThrownBy(() -> service.validarQuantidadeConhecimentos(0)).isInstanceOf(RegraNegocioException.class);
        assertThatThrownBy(() -> service.validarQuantidadeConhecimentos(-1)).isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void valorFaturaZeroOuNegativoLancaExcecao() {
        assertThatThrownBy(() -> service.validarValorFatura(BigDecimal.ZERO)).isInstanceOf(RegraNegocioException.class);
        assertThatThrownBy(() -> service.validarValorFatura(new BigDecimal("-1"))).isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void somenteConsultaQuandoTituloJaGerado() {
        assertThat(service.isSomenteConsulta(false, false, true, false, false)).isTrue();
    }

    @Test
    void somenteConsultaQuandoContabilizado() {
        assertThat(service.isSomenteConsulta(false, false, false, true, false)).isTrue();
    }

    @Test
    void somenteConsultaQuandoBloqueioLancamentoTardio() {
        assertThat(service.isSomenteConsulta(false, false, false, false, true)).isTrue();
    }

    @Test
    void somenteConsultaQuandoFaturaExistenteETituloBaixado() {
        assertThat(service.isSomenteConsulta(true, true, false, false, false)).isTrue();
    }

    @Test
    void faturaExistenteSemTituloBaixadoNaoESomenteConsulta() {
        assertThat(service.isSomenteConsulta(true, false, false, false, false)).isFalse();
    }

    @Test
    void nenhumaCondicaoAtivaPermiteEdicao() {
        assertThat(service.isSomenteConsulta(false, false, false, false, false)).isFalse();
    }
}
