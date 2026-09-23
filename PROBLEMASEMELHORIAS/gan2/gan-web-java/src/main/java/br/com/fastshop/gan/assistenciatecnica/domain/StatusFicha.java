package br.com.fastshop.gan.assistenciatecnica.domain;

/**
 * Máquina de estados da ficha técnica de assistência (RMA) — {@code EATEC->AST_FICHA}, lista
 * fechada de 11 valores confirmada por duas funções gêmeas e independentes no legado
 * (`ast_ficha()`/`manut_eatec.prg:1521-1533` e `StatusAT()`/`ganlib2.prg:76958-76985`). Ver
 * docs-claude/business-rules/10a-assistencia-tecnica-devolucao-fornecedor.md, seção 1.
 */
public enum StatusFicha {
    VAZIO(0),
    AGUARDANDO_COLETA(1),
    TRANSFERIDO_PARA_AT(2),
    AGUARDANDO_TRIAGEM(3),
    TRIAGEM_CONCLUIDA(4),
    EM_TERCEIROS(5),
    EM_APROVACAO_ORCAMENTO(6),
    AGUARDANDO_RETORNO_TROCA_GARANTIA(7),
    CANCELADA(8),
    ENCERRADA(9),
    FINALIZADO_MANUALMENTE(10);

    private final int codigoLegado;

    StatusFicha(int codigoLegado) {
        this.codigoLegado = codigoLegado;
    }

    public int getCodigoLegado() {
        return codigoLegado;
    }
}
