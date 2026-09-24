package br.com.fastshop.gan.parametros.celular.repository;

import br.com.fastshop.gan.parametros.celular.domain.PrecoCelular;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PrecoCelularRepository extends JpaRepository<PrecoCelular, PrecoCelular.Chave> {

    List<PrecoCelular> findByChaveOperadoraAndChaveTipoPlanoOperadora(String operadora, String tipoPlanoOperadora);

    List<PrecoCelular> findByCodigoRebate(String codigoRebate);
}
