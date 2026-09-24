package br.com.fastshop.gan.cadastros.repository;

import br.com.fastshop.gan.cadastros.domain.LogAlteracaoCliente;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LogAlteracaoClienteRepository extends JpaRepository<LogAlteracaoCliente, Long> {

    List<LogAlteracaoCliente> findByPessoaCodigoOrderByDataHoraDesc(String pessoaCodigo);
}
