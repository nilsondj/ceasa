package br.com.fastshop.gan.estoque.repository;

import br.com.fastshop.gan.estoque.domain.Estoque;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EstoqueRepository extends JpaRepository<Estoque, Long> {

    @Query("""
            SELECT e FROM Estoque e
            WHERE e.empresa.id.codigo = :empresaCodigo
              AND e.empresa.id.filial = :empresaFilial
              AND e.produto.id.fabricante = :produtoFabricante
              AND e.produto.id.codigo = :produtoCodigo
            """)
    Optional<Estoque> buscar(@Param("empresaCodigo") Integer empresaCodigo,
                              @Param("empresaFilial") String empresaFilial,
                              @Param("produtoFabricante") String produtoFabricante,
                              @Param("produtoCodigo") String produtoCodigo);
}
