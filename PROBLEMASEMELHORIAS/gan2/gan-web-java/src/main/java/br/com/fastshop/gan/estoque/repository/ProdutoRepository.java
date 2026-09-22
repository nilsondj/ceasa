package br.com.fastshop.gan.estoque.repository;

import br.com.fastshop.gan.estoque.domain.Produto;
import br.com.fastshop.gan.estoque.domain.ProdutoId;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProdutoRepository extends JpaRepository<Produto, ProdutoId> {
}
