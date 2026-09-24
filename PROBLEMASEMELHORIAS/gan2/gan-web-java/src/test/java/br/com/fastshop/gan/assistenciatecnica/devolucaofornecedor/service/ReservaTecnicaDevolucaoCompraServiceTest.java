package br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.domain.PedidoDevolucaoCompra;
import br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.repository.PedidoDevolucaoCompraRepository;
import br.com.fastshop.gan.estoque.domain.Estoque;
import br.com.fastshop.gan.estoque.domain.ReservaEstoque;
import br.com.fastshop.gan.estoque.repository.ReservaEstoqueRepository;
import br.com.fastshop.gan.estoque.service.ReservaEstoqueService;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Valida que a reserva técnica de um PDC nunca é liberada por expiração de tempo, só quando o
 * pedido correspondente deixa de existir.
 */
class ReservaTecnicaDevolucaoCompraServiceTest {

    private ReservaEstoqueService reservaEstoqueService;
    private ReservaEstoqueRepository reservaEstoqueRepository;
    private PedidoDevolucaoCompraRepository pedidoRepository;
    private ReservaTecnicaDevolucaoCompraService service;

    @BeforeEach
    void setUp() {
        reservaEstoqueService = mock(ReservaEstoqueService.class);
        reservaEstoqueRepository = mock(ReservaEstoqueRepository.class);
        pedidoRepository = mock(PedidoDevolucaoCompraRepository.class);
        service = new ReservaTecnicaDevolucaoCompraService(reservaEstoqueService, reservaEstoqueRepository, pedidoRepository);
    }

    private ReservaEstoque reserva(String referencia) {
        ReservaEstoque reserva = new ReservaEstoque();
        reserva.setReferenciaPedido(referencia);
        return reserva;
    }

    @Test
    void reservarUsaPrefixoPdcComIdDoPedido() {
        PedidoDevolucaoCompra pedido = new PedidoDevolucaoCompra();
        pedido.setId(42L);
        Estoque estoque = new Estoque();

        service.reservar(estoque, BigDecimal.TEN, pedido);

        verify(reservaEstoqueService).reservar(estoque, BigDecimal.TEN, "PDC_42");
    }

    @Test
    void naoLiberaReservaQuandoPedidoAindaExiste() {
        when(reservaEstoqueRepository.findByReferenciaPedidoStartingWithAndLiberadaFalse("PDC_"))
                .thenReturn(List.of(reserva("PDC_1")));
        when(pedidoRepository.existsById(1L)).thenReturn(true);

        int liberadas = service.liberarSemPedidoCorrespondente();

        assertThat(liberadas).isZero();
        verify(reservaEstoqueService, never()).liberar(any());
    }

    @Test
    void liberaReservaQuandoPedidoNaoExisteMais() {
        ReservaEstoque reserva = reserva("PDC_1");
        when(reservaEstoqueRepository.findByReferenciaPedidoStartingWithAndLiberadaFalse("PDC_"))
                .thenReturn(List.of(reserva));
        when(pedidoRepository.existsById(1L)).thenReturn(false);

        int liberadas = service.liberarSemPedidoCorrespondente();

        assertThat(liberadas).isEqualTo(1);
        verify(reservaEstoqueService, times(1)).liberar(reserva);
    }

    @Test
    void referenciaComFormatoInesperadoNaoEhLiberadaNemQuebraOLote() {
        when(reservaEstoqueRepository.findByReferenciaPedidoStartingWithAndLiberadaFalse("PDC_"))
                .thenReturn(List.of(reserva("PDC_abc")));

        int liberadas = service.liberarSemPedidoCorrespondente();

        assertThat(liberadas).isZero();
        verify(reservaEstoqueService, never()).liberar(any());
    }
}
