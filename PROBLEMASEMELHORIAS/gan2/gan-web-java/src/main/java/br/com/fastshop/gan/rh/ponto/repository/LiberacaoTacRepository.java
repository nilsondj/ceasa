package br.com.fastshop.gan.rh.ponto.repository;

import br.com.fastshop.gan.rh.ponto.domain.LiberacaoTac;
import br.com.fastshop.gan.rh.ponto.domain.TipoLiberacaoTac;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LiberacaoTacRepository extends JpaRepository<LiberacaoTac, Long> {

    List<LiberacaoTac> findByTipoAndFilial(TipoLiberacaoTac tipo, String filial);

    List<LiberacaoTac> findByTipoAndCracha(TipoLiberacaoTac tipo, String cracha);
}
