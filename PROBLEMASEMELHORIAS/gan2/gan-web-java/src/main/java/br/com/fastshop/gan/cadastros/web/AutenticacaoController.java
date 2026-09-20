package br.com.fastshop.gan.cadastros.web;

import br.com.fastshop.gan.cadastros.security.JwtService;
import br.com.fastshop.gan.cadastros.service.UsuarioService;
import br.com.fastshop.gan.cadastros.web.dto.LoginRequest;
import br.com.fastshop.gan.cadastros.web.dto.LoginResponse;
import jakarta.validation.Valid;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Login via API — equivalente a {@code apilg.prg}/{@code api-authentication.prg} do legado,
 * mas emitindo um JWT em vez de gravar sessão em {@code STTY}/terminal.
 * Ver docs-claude/business-rules/01b-login-senha-seguranca.md.
 */
@RestController
@RequestMapping("/api/auth")
public class AutenticacaoController {

    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final UsuarioService usuarioService;

    public AutenticacaoController(AuthenticationManager authenticationManager, JwtService jwtService,
                                   UsuarioService usuarioService) {
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
        this.usuarioService = usuarioService;
    }

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        // Spring Security valida a senha contra o hash BCrypt via GanUserDetailsService;
        // lança BadCredentialsException/DisabledException, tratadas em GlobalExceptionHandler.
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.codigoUsuario(), request.senha()));

        usuarioService.registrarAcesso(request.codigoUsuario());
        String token = jwtService.gerarToken(request.codigoUsuario());
        return LoginResponse.de(token);
    }
}
