package br.com.fastshop.gan.parametros.celular.repository;

import br.com.fastshop.gan.parametros.celular.domain.ComissaoHabilitacaoCelular;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ComissaoHabilitacaoCelularRepository extends JpaRepository<ComissaoHabilitacaoCelular, Long> {

    List<ComissaoHabilitacaoCelular> findByOperadoraAndTipoPlanoOperadoraAndAtivoTrue(
            String operadora, String tipoPlanoOperadora);
}
