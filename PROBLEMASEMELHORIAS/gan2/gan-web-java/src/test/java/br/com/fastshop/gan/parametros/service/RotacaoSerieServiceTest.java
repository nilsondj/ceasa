package br.com.fastshop.gan.parametros.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import org.junit.jupiter.api.Test;

/** Valida a rotação de série fiscal — equivalente a {@code GetNewSerie}. */
class RotacaoSerieServiceTest {

    private final RotacaoSerieService service = new RotacaoSerieService();

    @Test
    void ultimoDigitoNoveViraLetraAMantendoOPrefixo() {
        assertThat(service.proximaSerie("19")).isEqualTo("1A");
        assertThat(service.proximaSerie("9")).isEqualTo("A");
    }

    @Test
    void ultimoDigitoIncrementaEmUm() {
        assertThat(service.proximaSerie("1")).isEqualTo("2");
        assertThat(service.proximaSerie("18")).isEqualTo("19");
    }

    @Test
    void ultimaLetraIncrementaAsciiEmUm() {
        assertThat(service.proximaSerie("A")).isEqualTo("B");
        assertThat(service.proximaSerie("1K")).isEqualTo("1L");
    }

    @Test
    void mapeamentosHardcodedPreservados() {
        assertThat(service.proximaSerie("UN")).isEqualTo("U1");
        assertThat(service.proximaSerie("UM")).isEqualTo("UO");
    }

    @Test
    void serieVaziaOuNulaLancaExcecao() {
        assertThatThrownBy(() -> service.proximaSerie(null)).isInstanceOf(RegraNegocioException.class);
        assertThatThrownBy(() -> service.proximaSerie("")).isInstanceOf(RegraNegocioException.class);
    }
}
