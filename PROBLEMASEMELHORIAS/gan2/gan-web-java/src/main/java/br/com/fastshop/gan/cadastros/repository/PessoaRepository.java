package br.com.fastshop.gan.cadastros.repository;

import br.com.fastshop.gan.cadastros.domain.Pessoa;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PessoaRepository extends JpaRepository<Pessoa, String> {

    /** Equivale à ordem 3 de SCADGER no legado (busca por CNPJ/CPF). */
    Optional<Pessoa> findByCpfCnpj(String cpfCnpj);

    /** Equivale à ordem 2 de SCADGER no legado (busca por nome/razão social). */
    List<Pessoa> findByNomeContainingIgnoreCase(String nome);

    boolean existsByCpfCnpj(String cpfCnpj);
}
