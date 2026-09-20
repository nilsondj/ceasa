package br.com.fastshop.gan.cadastros.validation;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Reimplementa {@code Regra_Politica_Senhas} ({@code libsecurity.prg:874-940}, projeto legado
 * "RFS35964_001 - GAN Politica de Senhas") com valores padrão idênticos aos observados em
 * produção: mínimo 8 caracteres, máximo 13, exige letra + número + caractere especial, e não
 * permite reutilizar nenhuma das últimas 8 senhas.
 * Ver docs-claude/business-rules/01b-login-senha-seguranca.md#troca-de-senha-e-política-de-senha.
 *
 * <p><b>Nota de fidelidade:</b> o limite máximo de 13 caracteres no legado vinha do tamanho
 * físico da coluna {@code GANSENHA.SSENHA CHAR(20)} cifrada — uma limitação técnica antiga, não
 * uma exigência de segurança. Como aqui a senha é armazenada como hash BCrypt (tamanho fixo,
 * independente do tamanho da senha original), esse teto pode ser removido/aumentado com
 * segurança. Mantido como valor configurável (não hardcoded) para essa decisão ficar explícita
 * e fácil de mudar, em vez de silenciosamente herdada.
 */
@Component
public class PasswordPolicyValidator {

    public static final int TAMANHO_MINIMO_PADRAO = 8;
    public static final int TAMANHO_MAXIMO_PADRAO = 13;
    public static final int HISTORICO_MAXIMO_PADRAO = 8;

    private static final Pattern TEM_LETRA = Pattern.compile("[A-Za-z]");
    private static final Pattern TEM_NUMERO = Pattern.compile("[0-9]");
    private static final Pattern TEM_CARACTER_ESPECIAL = Pattern.compile("[^A-Za-z0-9]");

    private final int tamanhoMinimo;
    private final int tamanhoMaximo;

    public PasswordPolicyValidator() {
        this(TAMANHO_MINIMO_PADRAO, TAMANHO_MAXIMO_PADRAO);
    }

    public PasswordPolicyValidator(int tamanhoMinimo, int tamanhoMaximo) {
        this.tamanhoMinimo = tamanhoMinimo;
        this.tamanhoMaximo = tamanhoMaximo;
    }

    /**
     * Valida a política de senha, na mesma ordem em cascata do legado (a primeira violação
     * encontrada é a única reportada, igual ao {@code DO CASE} original).
     *
     * @param senhaNova       senha em texto plano a validar (nunca persistida em texto plano)
     * @param hashesAnteriores últimos hashes de senha do usuário (mais recente primeiro),
     *                        tipicamente vindos de {@code HistoricoSenhaRepository}
     * @param encoder         encoder usado para comparar a senha nova contra o histórico
     * @return lista de violações (vazia se a senha é aceita)
     */
    public List<String> validar(String senhaNova, List<String> hashesAnteriores, PasswordEncoder encoder) {
        List<String> violacoes = new ArrayList<>();

        if (senhaNova == null || senhaNova.length() < tamanhoMinimo) {
            violacoes.add("Senha deve conter no mínimo " + tamanhoMinimo + " caracteres");
            return violacoes;
        }
        if (senhaNova.length() > tamanhoMaximo) {
            violacoes.add("Senha não deve conter mais que " + tamanhoMaximo + " caracteres");
            return violacoes;
        }
        if (!TEM_LETRA.matcher(senhaNova).find()) {
            violacoes.add("Senha deve conter no mínimo uma letra");
            return violacoes;
        }
        if (!TEM_NUMERO.matcher(senhaNova).find()) {
            violacoes.add("Senha deve conter no mínimo um número");
            return violacoes;
        }
        if (!TEM_CARACTER_ESPECIAL.matcher(senhaNova).find()) {
            violacoes.add("Senha deve conter no mínimo um caractere diferente de letra e número");
            return violacoes;
        }
        if (hashesAnteriores != null) {
            int limite = Math.min(hashesAnteriores.size(), HISTORICO_MAXIMO_PADRAO);
            for (int i = 0; i < limite; i++) {
                if (encoder.matches(senhaNova, hashesAnteriores.get(i))) {
                    violacoes.add("Senha já foi utilizada nas últimas " + HISTORICO_MAXIMO_PADRAO
                            + " alterações anteriores");
                    return violacoes;
                }
            }
        }
        return violacoes;
    }
}
