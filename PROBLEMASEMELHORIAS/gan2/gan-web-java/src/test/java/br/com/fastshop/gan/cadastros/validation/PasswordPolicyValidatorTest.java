package br.com.fastshop.gan.cadastros.validation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Cobre a mesma cascata de regras documentada em
 * docs-claude/business-rules/01b-login-senha-seguranca.md ("Regras de Política de Senha").
 */
class PasswordPolicyValidatorTest {

    private final PasswordPolicyValidator validator = new PasswordPolicyValidator();
    private final PasswordEncoder encoder = new BCryptPasswordEncoder();

    @Test
    void senhaValidaNaoDeveGerarViolacoes() {
        List<String> violacoes = validator.validar("Senha#123", List.of(), encoder);
        assertThat(violacoes).isEmpty();
    }

    @Test
    void senhaMenorQueOMinimoDeveSerRejeitada() {
        List<String> violacoes = validator.validar("Ab#1", List.of(), encoder);
        assertThat(violacoes).singleElement().asString().contains("mínimo 8 caracteres");
    }

    @Test
    void senhaMaiorQueOMaximoDeveSerRejeitada() {
        List<String> violacoes = validator.validar("Senha#1234567890", List.of(), encoder);
        assertThat(violacoes).singleElement().asString().contains("não deve conter mais que 13");
    }

    @Test
    void senhaSemLetraDeveSerRejeitada() {
        List<String> violacoes = validator.validar("12345678#", List.of(), encoder);
        assertThat(violacoes).singleElement().asString().contains("mínimo uma letra");
    }

    @Test
    void senhaSemNumeroDeveSerRejeitada() {
        List<String> violacoes = validator.validar("Senha#abc", List.of(), encoder);
        assertThat(violacoes).singleElement().asString().contains("mínimo um número");
    }

    @Test
    void senhaSemCaractereEspecialDeveSerRejeitada() {
        List<String> violacoes = validator.validar("Senha1234", List.of(), encoder);
        assertThat(violacoes).singleElement().asString().contains("diferente de letra e número");
    }

    @Test
    void senhaJaUtilizadaNoHistoricoDeveSerRejeitada() {
        String hashAnterior = encoder.encode("Senha#123");
        List<String> violacoes = validator.validar("Senha#123", List.of(hashAnterior), encoder);
        assertThat(violacoes).singleElement().asString().contains("já foi utilizada");
    }
}
