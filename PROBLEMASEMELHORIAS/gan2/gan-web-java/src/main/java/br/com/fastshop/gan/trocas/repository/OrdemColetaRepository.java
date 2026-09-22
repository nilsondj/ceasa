package br.com.fastshop.gan.trocas.repository;

import br.com.fastshop.gan.trocas.domain.OrdemColeta;
import br.com.fastshop.gan.trocas.domain.Troca;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrdemColetaRepository extends JpaRepository<OrdemColeta, Long> {

    List<OrdemColeta> findByTroca(Troca troca);
}
