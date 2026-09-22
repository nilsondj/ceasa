package br.com.fastshop.gan.catalogo.repository;

import br.com.fastshop.gan.catalogo.domain.CodigoBarras;
import br.com.fastshop.gan.estoque.domain.Produto;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CodigoBarrasRepository extends JpaRepository<CodigoBarras, Long> {

    Optional<CodigoBarras> findByCodigoEan(String codigoEan);

    Optional<CodigoBarras> findByProduto(Produto produto);
}
