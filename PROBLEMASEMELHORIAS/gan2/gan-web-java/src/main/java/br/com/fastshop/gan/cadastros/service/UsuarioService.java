package br.com.fastshop.gan.cadastros.service;

import br.com.fastshop.gan.cadastros.domain.HistoricoSenha;
import br.com.fastshop.gan.cadastros.domain.Usuario;
import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.cadastros.repository.HistoricoSenhaRepository;
import br.com.fastshop.gan.cadastros.repository.UsuarioRepository;
import br.com.fastshop.gan.cadastros.validation.PasswordPolicyValidator;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Provisionamento de usuário e troca de senha — equivalente a {@code apilg.prg} (cadastro) e
 * {@code ChangePassword}/{@code Regra_Politica_Senhas} em {@code libsecurity.prg} (troca).
 * Ver docs-claude/business-rules/01b-login-senha-seguranca.md.
 */
@Service
public class UsuarioService {

    private final UsuarioRepository usuarioRepository;
    private final HistoricoSenhaRepository historicoSenhaRepository;
    private final PasswordPolicyValidator passwordPolicyValidator;
    private final PasswordEncoder passwordEncoder;

    public UsuarioService(UsuarioRepository usuarioRepository,
                           HistoricoSenhaRepository historicoSenhaRepository,
                           PasswordPolicyValidator passwordPolicyValidator,
                           PasswordEncoder passwordEncoder) {
        this.usuarioRepository = usuarioRepository;
        this.historicoSenhaRepository = historicoSenhaRepository;
        this.passwordPolicyValidator = passwordPolicyValidator;
        this.passwordEncoder = passwordEncoder;
    }

    /**
     * Troca de senha, aplicando a mesma política em cascata do legado (tamanho, letra, número,
     * caractere especial, não-reuso das últimas 8 senhas) — ver
     * {@link PasswordPolicyValidator}.
     *
     * <p>Diferente do legado — que gravava a senha padrão inicial {@code "FAST"} cifrada de
     * forma reversível para todo usuário novo (achado 🔴 da Fase 2) — o cadastro de usuário
     * novo nesta reescrita <b>exige</b> uma senha já em conformidade com a política desde a
     * criação; não existe senha padrão fixa.
     */
    @Transactional
    public void alterarSenha(String codigoUsuario, String senhaNova) {
        Usuario usuario = usuarioRepository.findById(codigoUsuario)
                .orElseThrow(() -> new RegraNegocioException("Usuário não encontrado: " + codigoUsuario));

        List<String> hashesAnteriores = historicoSenhaRepository
                .findByUsuarioCodigoOrderByDataAlteracaoDesc(codigoUsuario)
                .stream()
                .map(HistoricoSenha::getSenhaHash)
                .toList();

        List<String> violacoes = passwordPolicyValidator.validar(senhaNova, hashesAnteriores, passwordEncoder);
        if (!violacoes.isEmpty()) {
            throw new RegraNegocioException(String.join("; ", violacoes));
        }

        String novoHash = passwordEncoder.encode(senhaNova);
        usuario.setSenhaHash(novoHash);
        usuario.setDataUltimaAlteracaoSenha(LocalDate.now());
        usuarioRepository.save(usuario);

        historicoSenhaRepository.save(new HistoricoSenha(null, codigoUsuario, novoHash, LocalDateTime.now()));
    }

    public void registrarAcesso(String codigoUsuario) {
        usuarioRepository.findById(codigoUsuario).ifPresent(usuario -> {
            usuario.setDataUltimoAcesso(LocalDateTime.now());
            usuarioRepository.save(usuario);
        });
    }
}
