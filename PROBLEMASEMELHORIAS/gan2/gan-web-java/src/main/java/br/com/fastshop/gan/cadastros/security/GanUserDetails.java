package br.com.fastshop.gan.cadastros.security;

import br.com.fastshop.gan.cadastros.domain.Usuario;
import java.util.List;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;

/**
 * Adapta {@link Usuario} para o contrato do Spring Security.
 *
 * <p>O campo {@code enabled} reproduz a lógica de bloqueio implícito do legado (não existe um
 * único booleano "usuário bloqueado" no GAN — ver
 * docs-claude/business-rules/01b-login-senha-seguranca.md, seção "Bloqueio de Usuário"):
 * bloqueado se {@code SDESLIG=true}, OU nome vazio, OU filial vazia. O padrão de texto legado
 * (checar se {@code SNOMEREAL} contém "DESLIG"/"DEMIT"/etc.) não é replicado aqui porque, no
 * próprio legado, essas rotinas administrativas já normalizam isso para {@code SDESLIG=true} —
 * ver {@code apilg.prg:857-874}. Se dados migrados do legado ainda tiverem apenas o texto sem o
 * flag booleano atualizado, rodar uma migração de dados que sincroniza {@code desligado} antes
 * de ir para produção.
 */
public final class GanUserDetails extends User {

    private final Usuario usuario;

    public GanUserDetails(Usuario usuario) {
        super(usuario.getCodigo(), usuario.getSenhaHash(), isEnabled(usuario), true, true,
                !usuario.isDesligado(), authorities(usuario));
        this.usuario = usuario;
    }

    private static boolean isEnabled(Usuario usuario) {
        return !usuario.isDesligado()
                && usuario.getNomeReal() != null && !usuario.getNomeReal().isBlank()
                && usuario.getFilial() != null && !usuario.getFilial().isBlank();
    }

    private static List<GrantedAuthority> authorities(Usuario usuario) {
        String grupo = usuario.getGrupo() == null ? "SEM_GRUPO" : usuario.getGrupo();
        return List.of(new SimpleGrantedAuthority("ROLE_" + grupo.toUpperCase()));
    }

    public Usuario getUsuario() {
        return usuario;
    }
}
