package br.com.fastshop.gan.parametros.precotabela.repository;

import br.com.fastshop.gan.parametros.precotabela.domain.TabelaPrecoItem;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TabelaPrecoItemRepository extends JpaRepository<TabelaPrecoItem, Long> {

    Optional<TabelaPrecoItem> findByBnumAndBfilialAndBcod(String bnum, String bfilial, String bcod);

    List<TabelaPrecoItem> findByBnumAndBfilial(String bnum, String bfilial);
}
