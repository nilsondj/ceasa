package br.com.fastshop.gan.parametros.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.parametros.domain.PrazoRemessaFilial;
import br.com.fastshop.gan.parametros.repository.PrazoRemessaFilialRepository;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Valida o prazo de antecedência de remessa por dia da semana — equivalente a {@code busca_prazo_remessa}. */
class PrazoRemessaServiceTest {

    private PrazoRemessaFilialRepository repository;
    private PrazoRemessaService service;

    @BeforeEach
    void setUp() {
        repository = mock(PrazoRemessaFilialRepository.class);
        service = new PrazoRemessaService(repository);
    }

    @Test
    void semRegistroCadastradoUsaPadraoDeCincoDias() {
        when(repository.findById("01")).thenReturn(Optional.empty());

        assertThat(service.buscarPrazo("01", LocalDate.of(2026, 1, 5))).isEqualTo(5); // segunda
    }

    @Test
    void comRegistroUsaOValorDoDiaDaSemanaCorrespondente() {
        PrazoRemessaFilial prazo = new PrazoRemessaFilial();
        prazo.setFilial("63");
        prazo.setDomingo(1);
        prazo.setSegunda(3);
        prazo.setTerca(2);
        prazo.setQuarta(2);
        prazo.setQuinta(2);
        prazo.setSexta(2);
        prazo.setSabado(1);
        when(repository.findById("63")).thenReturn(Optional.of(prazo));

        assertThat(service.buscarPrazo("63", LocalDate.of(2026, 1, 5))).isEqualTo(3); // segunda
        assertThat(service.buscarPrazo("63", LocalDate.of(2026, 1, 4))).isEqualTo(1); // domingo
        assertThat(service.buscarPrazo("63", LocalDate.of(2026, 1, 3))).isEqualTo(1); // sabado
    }
}
