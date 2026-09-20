package br.com.fastshop.gan.cadastros.validation;

/**
 * Validação real de CPF/CNPJ (dígito verificador), algo que o sistema legado NÃO fazia — ver
 * docs-claude/business-rules/01a-cliente-fornecedor-credito.md: SCADGER.RCGC só era conferido
 * por tamanho/formato, nunca por dígito verificador. Esta é uma melhoria deliberada em relação
 * ao comportamento original, não uma réplica dele.
 */
public final class CpfCnpjUtil {

    private CpfCnpjUtil() {
    }

    /** Aceita string só com dígitos (limpar máscara antes de chamar). */
    public static boolean isValid(String valor) {
        if (valor == null) {
            return false;
        }
        String digits = valor.replaceAll("\\D", "");
        if (digits.length() == 11) {
            return isValidCpf(digits);
        }
        if (digits.length() == 14) {
            return isValidCnpj(digits);
        }
        return false;
    }

    public static boolean isValidCpf(String cpf) {
        if (cpf == null || cpf.length() != 11 || allDigitsEqual(cpf)) {
            return false;
        }
        int[] digits = toIntArray(cpf);

        int firstCheck = calculateCheckDigit(digits, 9, 10);
        if (firstCheck != digits[9]) {
            return false;
        }
        int secondCheck = calculateCheckDigit(digits, 10, 11);
        return secondCheck == digits[10];
    }

    public static boolean isValidCnpj(String cnpj) {
        if (cnpj == null || cnpj.length() != 14 || allDigitsEqual(cnpj)) {
            return false;
        }
        int[] digits = toIntArray(cnpj);
        int[] firstWeights = {5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2};
        int[] secondWeights = {6, 5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2};

        int firstCheck = calculateCheckDigit(digits, firstWeights);
        if (firstCheck != digits[12]) {
            return false;
        }
        int secondCheck = calculateCheckDigit(digits, secondWeights);
        return secondCheck == digits[13];
    }

    private static int calculateCheckDigit(int[] digits, int length, int startWeight) {
        int sum = 0;
        int weight = startWeight;
        for (int i = 0; i < length; i++) {
            sum += digits[i] * weight;
            weight--;
        }
        int remainder = sum % 11;
        return remainder < 2 ? 0 : 11 - remainder;
    }

    private static int calculateCheckDigit(int[] digits, int[] weights) {
        int sum = 0;
        for (int i = 0; i < weights.length; i++) {
            sum += digits[i] * weights[i];
        }
        int remainder = sum % 11;
        return remainder < 2 ? 0 : 11 - remainder;
    }

    private static boolean allDigitsEqual(String value) {
        char first = value.charAt(0);
        for (int i = 1; i < value.length(); i++) {
            if (value.charAt(i) != first) {
                return false;
            }
        }
        return true;
    }

    private static int[] toIntArray(String digits) {
        int[] result = new int[digits.length()];
        for (int i = 0; i < digits.length(); i++) {
            result[i] = Character.digit(digits.charAt(i), 10);
        }
        return result;
    }
}
