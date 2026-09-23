package br.com.fastshop.gan.parametros.repository;

import br.com.fastshop.gan.parametros.domain.SufixoCfop;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SufixoCfopRepository extends JpaRepository<SufixoCfop, Long> {

    Optional<SufixoCfop> findByTipoMovimentoAndComSubstituicaoTributaria(
            String tipoMovimento, boolean comSubstituicaoTributaria);
}
