package br.com.fastshop.gan.rh.ponto.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.rh.ponto.repository.MarcacaoRepository;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/** Valida o expurgo de 30 dias — equivalente a {@code TAC_LimparMarcacoes}. */
class ExpurgoMarcacaoServiceTest {

    @Test
    void expurgaRegistrosComMaisDe30Dias() {
        MarcacaoRepository repository = mock(MarcacaoRepository.class);
        LocalDate hoje = LocalDate.of(2026, 9, 24);
        when(repository.deleteByDataLessThanEqual(hoje.minusDays(30))).thenReturn(7L);

        long expurgados = new ExpurgoMarcacaoService(repository).expurgar(hoje);

        assertThat(expurgados).isEqualTo(7L);
        verify(repository).deleteByDataLessThanEqual(hoje.minusDays(30));
    }
}
