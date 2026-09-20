package br.com.fastshop.gan.cadastros.exception;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(RegraNegocioException.class)
    public ResponseEntity<Object> tratarRegraNegocio(RegraNegocioException ex) {
        return corpo(HttpStatus.UNPROCESSABLE_ENTITY, ex.getMessage());
    }

    @ExceptionHandler(PessoaBloqueadaException.class)
    public ResponseEntity<Object> tratarPessoaBloqueada(PessoaBloqueadaException ex) {
        return corpo(HttpStatus.FORBIDDEN, ex.getMessage());
    }

    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<Object> tratarCredenciaisInvalidas(BadCredentialsException ex) {
        return corpo(HttpStatus.UNAUTHORIZED, "Usuário ou senha inválidos");
    }

    @ExceptionHandler(DisabledException.class)
    public ResponseEntity<Object> tratarUsuarioDesligado(DisabledException ex) {
        // Equivale ao código de restrição "02" do legado — ver
        // docs-claude/business-rules/01b-login-senha-seguranca.md, seção "Bloqueio de Usuário".
        return corpo(HttpStatus.FORBIDDEN, "Usuário sem acesso (desligado ou cadastro incompleto)");
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Object> tratarValidacao(MethodArgumentNotValidException ex) {
        String mensagens = ex.getBindingResult().getFieldErrors().stream()
                .map(erro -> erro.getField() + ": " + erro.getDefaultMessage())
                .reduce((a, b) -> a + "; " + b)
                .orElse("Dados inválidos");
        return corpo(HttpStatus.BAD_REQUEST, mensagens);
    }

    private ResponseEntity<Object> corpo(HttpStatus status, String mensagem) {
        Map<String, Object> corpo = new LinkedHashMap<>();
        corpo.put("timestamp", Instant.now().toString());
        corpo.put("status", status.value());
        corpo.put("mensagem", mensagem);
        return ResponseEntity.status(status).body(corpo);
    }
}
