package br.com.fastshop.gan.fiscalsaida.repository;

import br.com.fastshop.gan.fiscalsaida.domain.FrNfe;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FrNfeRepository extends JpaRepository<FrNfe, Long> {

    Optional<FrNfe> findByEntSaiAndKeydocOri(String entSai, String keydocOri);
}
