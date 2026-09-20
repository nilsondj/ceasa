package br.com.fastshop.gan.cadastros.exception;

/** Violação de uma regra de negócio documentada (não um erro técnico). */
public class RegraNegocioException extends RuntimeException {

    public RegraNegocioException(String message) {
        super(message);
    }
}
