package br.com.fastshop.gan.cadastros.repository;

import br.com.fastshop.gan.cadastros.domain.CepEndereco;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CepEnderecoRepository extends JpaRepository<CepEndereco, String> {
}
