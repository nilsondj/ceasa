package br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.domain.ContextoFiscalDevolucaoCompra;
import br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.domain.ItemPedidoDevolucaoCompra;
import br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.domain.PedidoDevolucaoCompra;
import br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.repository.ItemPedidoDevolucaoCompraRepository;
import br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.repository.PedidoDevolucaoCompraRepository;
import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Valida a criação de PDEVCOMP/PDEVCOMPITENS a partir de valores fiscais já resolvidos. */
class CriacaoPedidoDevolucaoCompraServiceTest {

    private PedidoDevolucaoCompraRepository pedidoRepository;
    private ItemPedidoDevolucaoCompraRepository itemRepository;
    private CriacaoPedidoDevolucaoCompraService service;

    @BeforeEach
    void setUp() {
        pedidoRepository = mock(PedidoDevolucaoCompraRepository.class);
        itemRepository = mock(ItemPedidoDevolucaoCompraRepository.class);
        service = new CriacaoPedidoDevolucaoCompraService(pedidoRepository, itemRepository);
        when(pedidoRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(itemRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private ContextoFiscalDevolucaoCompra fiscal() {
        return new ContextoFiscalDevolucaoCompra(new BigDecimal("10"), new BigDecimal("5"), new BigDecimal("2"),
                new BigDecimal("1"), new BigDecimal("3"), new BigDecimal("4"), new BigDecimal("1.5"));
    }

    private ItemPedidoDevolucaoCompra item() {
        ItemPedidoDevolucaoCompra item = new ItemPedidoDevolucaoCompra();
        item.setCodigoProduto("PROD1");
        item.setQuantidade(BigDecimal.ONE);
        return item;
    }

    @Test
    void semItensLancaExcecao() {
        assertThatThrownBy(() -> service.criar(1, "01", "FORN1", "CHAVE1", fiscal(), List.of()))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void criaCabecalhoComValoresFiscaisRecebidos() {
        PedidoDevolucaoCompra pedido = service.criar(1, "01", "FORN1", "CHAVE1", fiscal(), List.of(item()));

        assertThat(pedido.getFornecedor()).isEqualTo("FORN1");
        assertThat(pedido.getValorIcms()).isEqualByComparingTo("10");
        assertThat(pedido.getValorIcmsSt()).isEqualByComparingTo("5");
        assertThat(pedido.getChaveDocumentoEstoque()).isEqualTo("CHAVE1");
        assertThat(pedido.getDataCriacao()).isNotNull();
        assertThat(pedido.isFechado()).isFalse();
    }

    @Test
    void associaCadaItemAoPedidoCriado() {
        ItemPedidoDevolucaoCompra item = item();

        PedidoDevolucaoCompra pedido = service.criar(1, "01", "FORN1", "CHAVE1", fiscal(), List.of(item));

        assertThat(item.getPedido()).isEqualTo(pedido);
        verify(itemRepository, times(1)).save(item);
    }
}
