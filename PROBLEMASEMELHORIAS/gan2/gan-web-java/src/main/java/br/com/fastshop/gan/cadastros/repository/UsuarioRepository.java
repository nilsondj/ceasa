package br.com.fastshop.gan.cadastros.repository;

import br.com.fastshop.gan.cadastros.domain.Usuario;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UsuarioRepository extends JpaRepository<Usuario, String> {

    Optional<Usuario> findByCracha(Integer cracha);
}
