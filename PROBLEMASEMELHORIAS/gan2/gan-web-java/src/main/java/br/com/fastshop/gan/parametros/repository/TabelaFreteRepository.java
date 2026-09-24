package br.com.fastshop.gan.parametros.repository;

import br.com.fastshop.gan.parametros.domain.TabelaFrete;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TabelaFreteRepository extends JpaRepository<TabelaFrete, Long> {

    Optional<TabelaFrete> findByEmpresaAndFilialAndTabelaAndTipoTransporte(
            Integer empresa, String filial, String tabela, String tipoTransporte);
}
