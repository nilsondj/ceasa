package br.com.fastshop.gan.assistenciatecnica.repository;

import br.com.fastshop.gan.assistenciatecnica.domain.FichaTecnica;
import br.com.fastshop.gan.assistenciatecnica.domain.LogFicha;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LogFichaRepository extends JpaRepository<LogFicha, Long> {

    List<LogFicha> findByFichaOrderBySequenciaDesc(FichaTecnica ficha);

    Optional<LogFicha> findFirstByFichaOrderBySequenciaDesc(FichaTecnica ficha);
}
