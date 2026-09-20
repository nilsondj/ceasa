package br.com.fastshop.gan.cadastros.security;

import br.com.fastshop.gan.cadastros.repository.UsuarioRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

/** Equivalente a {@code Authenticate}/{@code apilg.prg} do sistema legado. */
@Service
public class GanUserDetailsService implements UserDetailsService {

    private final UsuarioRepository usuarioRepository;

    public GanUserDetailsService(UsuarioRepository usuarioRepository) {
        this.usuarioRepository = usuarioRepository;
    }

    @Override
    public UserDetails loadUserByUsername(String codigo) throws UsernameNotFoundException {
        return usuarioRepository.findById(codigo)
                .map(GanUserDetails::new)
                .orElseThrow(() -> new UsernameNotFoundException("Usuário não encontrado: " + codigo));
    }
}
