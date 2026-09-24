package br.com.fastshop.gan.listacasamento.repository;

import br.com.fastshop.gan.listacasamento.domain.ListaCasamento;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ListaCasamentoRepository extends JpaRepository<ListaCasamento, Long> {
}
