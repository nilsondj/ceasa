package br.com.fastshop.gan.parametros.repository;

import br.com.fastshop.gan.parametros.domain.Feriado;
import java.time.LocalDate;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FeriadoRepository extends JpaRepository<Feriado, Long> {

    Optional<Feriado> findByData(LocalDate data);
}
