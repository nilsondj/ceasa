package br.com.fastshop.gan.listacasamento.integracao.repository;

import br.com.fastshop.gan.listacasamento.integracao.domain.RegistroStatusAf;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RegistroStatusAfRepository extends JpaRepository<RegistroStatusAf, Long> {

    List<RegistroStatusAf> findByEnviadoFalseOrderByDataCriacaoAsc();

    List<RegistroStatusAf> findByEnviadoTrueAndDataEnvioBefore(LocalDateTime limite);
}
