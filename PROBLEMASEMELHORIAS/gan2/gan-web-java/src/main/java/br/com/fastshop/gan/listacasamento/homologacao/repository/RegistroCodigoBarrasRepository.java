package br.com.fastshop.gan.listacasamento.homologacao.repository;

import br.com.fastshop.gan.listacasamento.homologacao.domain.RegistroCodigoBarras;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RegistroCodigoBarrasRepository extends JpaRepository<RegistroCodigoBarras, Long> {

    Optional<RegistroCodigoBarras> findByCodigoProduto(String codigoProduto);

    Optional<RegistroCodigoBarras> findByCodigoBarraComercial(String codigoBarraComercial);

    Optional<RegistroCodigoBarras> findByCodigoBarraFastShop(String codigoBarraFastShop);
}
