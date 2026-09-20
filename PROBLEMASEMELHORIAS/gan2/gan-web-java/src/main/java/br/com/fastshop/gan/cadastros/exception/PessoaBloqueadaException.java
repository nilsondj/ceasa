package br.com.fastshop.gan.cadastros.exception;

import br.com.fastshop.gan.cadastros.domain.StatusCadastro;

/**
 * Lançada quando uma operação (ex.: venda) é tentada contra uma {@code Pessoa} bloqueada.
 * Equivale às diversas mensagens de "cliente bloqueado" documentadas em
 * docs-claude/business-rules/01a-cliente-fornecedor-credito.md.
 */
public class PessoaBloqueadaException extends RegraNegocioException {

    private final StatusCadastro status;

    public PessoaBloqueadaException(String codigoPessoa, StatusCadastro status, String motivo) {
        super("Pessoa " + codigoPessoa + " está bloqueada (" + status + "): " + motivo);
        this.status = status;
    }

    public StatusCadastro getStatus() {
        return status;
    }
}
