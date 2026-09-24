package br.com.fastshop.gan.estoque.repository;

import br.com.fastshop.gan.estoque.domain.ReservaEstoque;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReservaEstoqueRepository extends JpaRepository<ReservaEstoque, Long> {

    @Query("""
            SELECT r FROM ReservaEstoque r
            WHERE r.liberada = false AND r.dataExpiracao < :agora
            """)
    List<ReservaEstoque> buscarExpiradasNaoLiberadas(@Param("agora") LocalDateTime agora);

    /** Usado por {@code ReservaTecnicaDevolucaoCompraService} (módulo Assistência Técnica) para
     *  localizar reservas técnicas {@code "PDC_"+pedido}, que nunca expiram por tempo. */
    List<ReservaEstoque> findByReferenciaPedidoStartingWithAndLiberadaFalse(String prefixoReferencia);
}
