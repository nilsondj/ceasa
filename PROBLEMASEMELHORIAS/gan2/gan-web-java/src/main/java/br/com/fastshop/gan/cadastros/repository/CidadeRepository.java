package br.com.fastshop.gan.cadastros.repository;

import br.com.fastshop.gan.cadastros.domain.Cidade;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CidadeRepository extends JpaRepository<Cidade, Long> {
}
