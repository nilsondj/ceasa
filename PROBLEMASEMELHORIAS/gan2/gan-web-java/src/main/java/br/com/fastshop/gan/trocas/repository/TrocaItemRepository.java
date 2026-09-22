package br.com.fastshop.gan.trocas.repository;

import br.com.fastshop.gan.trocas.domain.Troca;
import br.com.fastshop.gan.trocas.domain.TrocaItem;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TrocaItemRepository extends JpaRepository<TrocaItem, Long> {

    List<TrocaItem> findByTroca(Troca troca);
}
