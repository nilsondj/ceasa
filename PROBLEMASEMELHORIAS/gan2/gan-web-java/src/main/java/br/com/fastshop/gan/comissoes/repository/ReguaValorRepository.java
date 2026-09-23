package br.com.fastshop.gan.comissoes.repository;

import br.com.fastshop.gan.comissoes.domain.ReguaValor;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReguaValorRepository extends JpaRepository<ReguaValor, Long> {

    List<ReguaValor> findByChaveOrderById(String chave);

    void deleteByChave(String chave);
}
