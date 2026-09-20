package br.com.fastshop.gan.cadastros.web;

import br.com.fastshop.gan.cadastros.service.UsuarioService;
import br.com.fastshop.gan.cadastros.web.dto.AlterarSenhaRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Equivalente a {@code ChangePassword} em {@code libsecurity.prg}. */
@RestController
@RequestMapping("/api/usuarios")
public class UsuarioController {

    private final UsuarioService usuarioService;

    public UsuarioController(UsuarioService usuarioService) {
        this.usuarioService = usuarioService;
    }

    @PostMapping("/minha-senha")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void alterarPropriaSenha(@Valid @RequestBody AlterarSenhaRequest request, Authentication authentication) {
        usuarioService.alterarSenha(authentication.getName(), request.senhaNova());
    }
}
