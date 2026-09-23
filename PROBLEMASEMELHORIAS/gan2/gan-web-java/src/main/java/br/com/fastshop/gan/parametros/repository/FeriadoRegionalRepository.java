package br.com.fastshop.gan.parametros.repository;

import br.com.fastshop.gan.parametros.domain.FeriadoRegional;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FeriadoRegionalRepository extends JpaRepository<FeriadoRegional, Long> {

    List<FeriadoRegional> findByMesAndDia(int mes, int dia);
}
