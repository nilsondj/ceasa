package br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.repository;

import br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.domain.ItemPedidoDevolucaoCompra;
import br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.domain.PedidoDevolucaoCompra;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ItemPedidoDevolucaoCompraRepository extends JpaRepository<ItemPedidoDevolucaoCompra, Long> {

    List<ItemPedidoDevolucaoCompra> findByPedido(PedidoDevolucaoCompra pedido);
}
