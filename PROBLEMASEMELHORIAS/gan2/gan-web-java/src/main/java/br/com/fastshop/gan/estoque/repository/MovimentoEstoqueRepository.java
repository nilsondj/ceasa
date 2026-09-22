package br.com.fastshop.gan.estoque.repository;

import br.com.fastshop.gan.estoque.domain.MovimentoEstoque;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MovimentoEstoqueRepository extends JpaRepository<MovimentoEstoque, Long> {

    List<MovimentoEstoque> findByEstoque_IdOrderByDataMovimentoAsc(Long estoqueId);
}
