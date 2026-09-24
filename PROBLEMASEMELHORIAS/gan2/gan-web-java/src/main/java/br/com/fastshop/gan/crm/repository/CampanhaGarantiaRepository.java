package br.com.fastshop.gan.crm.repository;

import br.com.fastshop.gan.crm.domain.CampanhaGarantia;
import br.com.fastshop.gan.crm.domain.StatusCampanhaGarantia;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CampanhaGarantiaRepository extends JpaRepository<CampanhaGarantia, Long> {

    List<CampanhaGarantia> findByStatusAndDataTerminoLessThanEqual(StatusCampanhaGarantia status, LocalDate data);

    List<CampanhaGarantia> findByCertificado(String certificado);
}
