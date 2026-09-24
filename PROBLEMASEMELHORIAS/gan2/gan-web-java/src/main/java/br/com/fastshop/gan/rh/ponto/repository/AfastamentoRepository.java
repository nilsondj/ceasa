package br.com.fastshop.gan.rh.ponto.repository;

import br.com.fastshop.gan.rh.ponto.domain.Afastamento;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AfastamentoRepository extends JpaRepository<Afastamento, Long> {

    List<Afastamento> findByCracha(String cracha);
}
