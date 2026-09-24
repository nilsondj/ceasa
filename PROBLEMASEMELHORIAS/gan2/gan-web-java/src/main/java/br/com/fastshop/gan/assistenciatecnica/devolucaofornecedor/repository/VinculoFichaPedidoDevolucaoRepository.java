package br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.repository;

import br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.domain.VinculoFichaPedidoDevolucao;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VinculoFichaPedidoDevolucaoRepository extends JpaRepository<VinculoFichaPedidoDevolucao, Long> {

    List<VinculoFichaPedidoDevolucao> findByPedidoId(Long pedidoId);
}
