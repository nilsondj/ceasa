package br.com.fastshop.gan.estoque.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.estoque.domain.Estoque;
import br.com.fastshop.gan.estoque.domain.ReservaEstoque;
import br.com.fastshop.gan.estoque.repository.EstoqueRepository;
import br.com.fastshop.gan.estoque.repository.ReservaEstoqueRepository;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ReservaEstoqueServiceTest {

    private EstoqueRepository estoqueRepository;
    private ReservaEstoqueRepository reservaRepository;
    private ReservaEstoqueService service;
    private Estoque estoque;

    @BeforeEach
    void setUp() {
        estoqueRepository = mock(EstoqueRepository.class);
        reservaRepository = mock(ReservaEstoqueRepository.class);
        when(estoqueRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(reservaRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service = new ReservaEstoqueService(estoqueRepository, reservaRepository, 24);

        estoque = new Estoque();
        estoque.setId(1L);
        estoque.setQuantidadeAtual(new BigDecimal("10"));
        estoque.setQuantidadeReservada(BigDecimal.ZERO);
    }

    @Test
    void reservaDentroDoSaldoDisponivelEAceita() {
        ReservaEstoque reserva = service.reservar(estoque, new BigDecimal("4"), "PED1");

        assertThat(reserva.getQuantidade()).isEqualByComparingTo("4");
        assertThat(estoque.getQuantidadeReservada()).isEqualByComparingTo("4");
        assertThat(estoque.getQuantidadeDisponivel()).isEqualByComparingTo("6");
    }

    @Test
    void reservaAcimaDoDisponivelEBloqueada() {
        assertThatThrownBy(() -> service.reservar(estoque, new BigDecimal("11"), "PED1"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("insuficiente");
    }

    @Test
    void naoConsomeSaldoJaReservadoPorOutraReserva() {
        service.reservar(estoque, new BigDecimal("7"), "PED1");

        assertThatThrownBy(() -> service.reservar(estoque, new BigDecimal("5"), "PED2"))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void liberarDevolveSaldoParaDisponivel() {
        ReservaEstoque reserva = service.reservar(estoque, new BigDecimal("4"), "PED1");

        service.liberar(reserva);

        assertThat(reserva.isLiberada()).isTrue();
        assertThat(estoque.getQuantidadeReservada()).isEqualByComparingTo("0");
        assertThat(estoque.getQuantidadeDisponivel()).isEqualByComparingTo("10");
    }

    @Test
    void liberarDuasVezesENoOp() {
        ReservaEstoque reserva = service.reservar(estoque, new BigDecimal("4"), "PED1");
        service.liberar(reserva);

        service.liberar(reserva);

        assertThat(estoque.getQuantidadeReservada()).isEqualByComparingTo("0");
    }
}
