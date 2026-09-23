package br.com.fastshop.gan.comissoes.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.comissoes.domain.ReguaValor;
import br.com.fastshop.gan.comissoes.repository.ReguaValorRepository;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * Valida o mecanismo Régua (cache, réguas especiais/virtuais, fail-fast) — ver
 * docs-claude/business-rules/05b-comissao-regua-extrato.md.
 */
class ReguaServiceTest {

    private ReguaValorRepository repository;
    private ReguaService service;

    @BeforeEach
    void setUp() {
        repository = mock(ReguaValorRepository.class);
        service = new ReguaService(repository, 0, List.of("_ASSCOML", "_RUA", "_GREGIONAL", "_GGERALOPER"));
    }

    @Test
    void valoresLeDoRepositorioECacheiaEmMemoria() {
        when(repository.findByChaveOrderById("_garantia"))
                .thenReturn(List.of(new ReguaValor("_garantia", "GX"), new ReguaValor("_garantia", "G2")));

        List<String> primeira = service.valores("_garantia");
        List<String> segunda = service.valores("_garantia");

        assertThat(primeira).containsExactly("GX", "G2");
        assertThat(segunda).containsExactly("GX", "G2");
        verify(repository, times(1)).findByChaveOrderById("_garantia");
    }

    @Test
    void reguaNaoCadastradaLancaExcecao() {
        when(repository.findByChaveOrderById("_inexistente")).thenReturn(List.of());

        assertThatThrownBy(() -> service.valores("_inexistente"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("_inexistente");
    }

    @Test
    void reguaVirtualLancaExcecaoAoInvesDeConsultarBanco() {
        assertThatThrownBy(() -> service.valores("_RUA"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("virtual");
        verify(repository, never()).findByChaveOrderById(any());
    }

    @Test
    void concatenadoUsaSeparadorUnderlinePorPadrao() {
        when(repository.findByChaveOrderById("_nio"))
                .thenReturn(List.of(new ReguaValor("_nio", "AB"), new ReguaValor("_nio", "CD")));

        assertThat(service.concatenado("_nio")).isEqualTo("AB_CD");
    }

    @Test
    void concatenadoSemSeparadorParaReguaEspecial() {
        when(repository.findByChaveOrderById("_TRSUF"))
                .thenReturn(List.of(new ReguaValor("_TRSUF", "AB"), new ReguaValor("_TRSUF", "CD")));

        assertThat(service.concatenado("_TRSUF")).isEqualTo("ABCD");
    }

    @Test
    void prefixoNaReguaChecaTodosOsValoresCadastrados() {
        when(repository.findByChaveOrderById("_combo"))
                .thenReturn(List.of(new ReguaValor("_combo", "CB")));

        assertThat(service.prefixoNaRegua("_combo", "CB12345")).isTrue();
        assertThat(service.prefixoNaRegua("_combo", "XX12345")).isFalse();
        assertThat(service.prefixoNaRegua("_combo", null)).isFalse();
    }

    @Test
    void contemValorComparaValorExato() {
        when(repository.findByChaveOrderById("_TAB_EXC_COMIS_SEG"))
                .thenReturn(List.of(new ReguaValor("_TAB_EXC_COMIS_SEG", "92")));

        assertThat(service.contemValor("_TAB_EXC_COMIS_SEG", "92")).isTrue();
        assertThat(service.contemValor("_TAB_EXC_COMIS_SEG", "9")).isFalse();
    }

    @Test
    void valorNumericoUnicoConverteParaBigDecimal() {
        when(repository.findByChaveOrderById("_COMISGIAR"))
                .thenReturn(List.of(new ReguaValor("_COMISGIAR", "4.5")));

        assertThat(service.valorNumericoUnico("_COMISGIAR")).isEqualByComparingTo(new BigDecimal("4.5"));
    }

    @Test
    void valorNumericoUnicoComMaisDeUmValorLancaExcecao() {
        when(repository.findByChaveOrderById("_COMISGIAR"))
                .thenReturn(List.of(new ReguaValor("_COMISGIAR", "4.5"), new ReguaValor("_COMISGIAR", "5")));

        assertThatThrownBy(() -> service.valorNumericoUnico("_COMISGIAR"))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void valorNumericoUnicoNaoNumericoLancaExcecao() {
        when(repository.findByChaveOrderById("_COMISGIAR"))
                .thenReturn(List.of(new ReguaValor("_COMISGIAR", "abc")));

        assertThatThrownBy(() -> service.valorNumericoUnico("_COMISGIAR"))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void gravarSubstituiValoresEInvalidaCache() {
        when(repository.findByChaveOrderById("_combo"))
                .thenReturn(List.of(new ReguaValor("_combo", "CB")))
                .thenReturn(List.of(new ReguaValor("_combo", "NOVO")));

        assertThat(service.valores("_combo")).containsExactly("CB");

        service.gravar("_combo", List.of("NOVO"));

        verify(repository).deleteByChave("_combo");
        ArgumentCaptor<ReguaValor> captor = ArgumentCaptor.forClass(ReguaValor.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getChave()).isEqualTo("_combo");
        assertThat(captor.getValue().getValor()).isEqualTo("NOVO");
        assertThat(service.valores("_combo")).containsExactly("NOVO");
        verify(repository, times(2)).findByChaveOrderById("_combo");
    }

    @Test
    void gravarComListaVaziaLancaExcecao() {
        assertThatThrownBy(() -> service.gravar("_combo", List.of()))
                .isInstanceOf(RegraNegocioException.class);
    }
}
