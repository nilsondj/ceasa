package br.com.fastshop.gan.diversos.correio.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.diversos.correio.domain.ItemReservaPostal;
import br.com.fastshop.gan.diversos.correio.domain.ObjetoPostal;
import br.com.fastshop.gan.diversos.correio.repository.ObjetoPostalRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Valida a reserva de objetos para um romaneio. A atomicidade real da reversão (achado 🔴 da
 * Fase 2) é garantida pelo {@code @Transactional} do método, não testável por mock isolado — este
 * teste cobre a lógica de seleção e a exceção lançada quando falta objeto disponível.
 */
class ReservaObjetoPostalServiceTest {

    private ObjetoPostalRepository repository;
    private ReservaObjetoPostalService service;

    @BeforeEach
    void setUp() {
        repository = mock(ObjetoPostalRepository.class);
        service = new ReservaObjetoPostalService(repository);
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private ObjetoPostal objetoDisponivel(long numeroSequencial) {
        ObjetoPostal objeto = new ObjetoPostal();
        objeto.setNumeroSequencial(numeroSequencial);
        objeto.setFilialObjeto("01");
        objeto.setTipo("S");
        return objeto;
    }

    @Test
    void reservaOObjetoDisponivelMaisAntigoParaCadaItem() {
        when(repository.findFirstByFilialObjetoAndTipoAndNumeroDocumentoOrderByNumeroSequencialAsc("01", "S", 0L))
                .thenReturn(Optional.of(objetoDisponivel(10)));

        List<ObjetoPostal> reservados = service.reservarRomaneio(1, "01", 999L, LocalDate.now(),
                List.of(new ItemReservaPostal("S", 12345L, "1", new BigDecimal("1.5"), new BigDecimal("100.00"))));

        assertThat(reservados).hasSize(1);
        assertThat(reservados.get(0).getNumeroDocumento()).isEqualTo(12345L);
        assertThat(reservados.get(0).getRomaneio()).isEqualTo(999L);
    }

    @Test
    void faltaDeObjetoDisponivelLancaExcecao() {
        when(repository.findFirstByFilialObjetoAndTipoAndNumeroDocumentoOrderByNumeroSequencialAsc("01", "S", 0L))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.reservarRomaneio(1, "01", 999L, LocalDate.now(),
                List.of(new ItemReservaPostal("S", 12345L, "1", BigDecimal.ONE, BigDecimal.TEN))))
                .isInstanceOf(RegraNegocioException.class);
    }
}
