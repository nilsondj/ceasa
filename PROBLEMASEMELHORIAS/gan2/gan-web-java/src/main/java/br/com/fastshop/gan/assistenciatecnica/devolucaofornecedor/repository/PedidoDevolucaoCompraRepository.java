package br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.repository;

import br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.domain.PedidoDevolucaoCompra;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PedidoDevolucaoCompraRepository extends JpaRepository<PedidoDevolucaoCompra, Long> {
}
