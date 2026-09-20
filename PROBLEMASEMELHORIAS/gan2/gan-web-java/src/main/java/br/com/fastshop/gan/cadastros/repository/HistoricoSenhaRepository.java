package br.com.fastshop.gan.cadastros.repository;

import br.com.fastshop.gan.cadastros.domain.HistoricoSenha;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface HistoricoSenhaRepository extends JpaRepository<HistoricoSenha, Long> {

    List<HistoricoSenha> findByUsuarioCodigoOrderByDataAlteracaoDesc(String usuarioCodigo);
}
