package br.com.fastshop.gan.assistenciatecnica.domain;

/**
 * Catálogo de eventos da ficha técnica — {@code EATEC_LOG->AEV_FICHA}, 25 valores fechados
 * ({@code EventoAT()}, `ganlib2.prg:76990-77047`). O evento é o "porquê" de cada mudança de
 * status. Ver docs-claude/business-rules/10a-assistencia-tecnica-devolucao-fornecedor.md,
 * seção 1.1.
 *
 * <p><b>Nota de escopo:</b> o evento 16 ("Canc.Devolucao de Compra") está catalogado no legado
 * mas nunca é disparado (achado da Fase 2 — grep exaustivo não encontrou nenhuma chamada); mantido
 * aqui só por completude do catálogo, não usado por nenhum serviço desta reescrita.
 */
public enum EventoFicha {
    FICHA_CRIADA(1, "Ficha tecnica criada"),
    FICHA_CANCELADA(2, "Ficha tecnica cancelada"),
    TRANSFERIDO_PARA_AT(3, "Transferido para AT"),
    CANCELAMENTO_TRANSFERENCIA_AT(4, "Canc.da Transferencia para AT"),
    CONFIRMACAO_ENTRADA(5, "Confirmacao de entrada"),
    CANCELAMENTO_ENTRADA(6, "Canc.de Entrada"),
    TRIAGEM_REALIZADA(7, "Triagem realizada"),
    TRATATIVA_TRIAGEM(8, "Tratativa de triagem"),
    ENVIO_CONSERTO(9, "Envio/conserto (SC)"),
    CANCELAMENTO_ENVIO_CONSERTO(10, "Canc.do Envio/Conserto (SC)"),
    ORCAMENTO_LANCADO(11, "Orcamento lancado no sistema"),
    ORCAMENTO_APROVADO(12, "Orcamento aprovado"),
    ENVIADO_PARA_LOJA(13, "Enviado para Loja (TQ)"),
    CANCELAMENTO_ENVIO_LOJA(14, "Canc.do Envio Loja (TQ)"),
    DEVOLUCAO_COMPRA(15, "Devolucao de Compra (DC)"),
    CANCELAMENTO_DEVOLUCAO_COMPRA(16, "Canc.Devolucao de Compra (DC)"),
    RETORNO_ASSISTENCIA(17, "Retorno de Assistencia (QR)"),
    CANCELAMENTO_RETORNO_ASSISTENCIA(18, "Canc.Retorno de Assistencia (QR)"),
    RETORNO_ASSISTENCIA_SEM_SOLUCAO(19, "Retorno assistencia s/solucao"),
    TROCA_GARANTIA_EMITIDA(20, "Troca/Garantia emitida (TA)"),
    PRODUTO_TRANSFERIDO_RUA_B(21, "Produto transferido para rua B"),
    BAIXADO_POR_INVENTARIO(22, "Baixado por Inventario"),
    EMISSAO_NF_OUTRAS_SAIDAS(23, "Emissao NF Outras Saidas (OS)"),
    AJUSTE_MANUAL_REVERSA(24, "Ajuste manual de ficha tecnica - Reversa"),
    RETRIAGEM_REALIZADA(25, "Re-triagem realizada");

    private final int codigoLegado;
    private final String descricao;

    EventoFicha(int codigoLegado, String descricao) {
        this.codigoLegado = codigoLegado;
        this.descricao = descricao;
    }

    public int getCodigoLegado() {
        return codigoLegado;
    }

    public String getDescricao() {
        return descricao;
    }

    public static EventoFicha porCodigoLegado(int codigoLegado) {
        for (EventoFicha evento : values()) {
            if (evento.codigoLegado == codigoLegado) {
                return evento;
            }
        }
        throw new IllegalArgumentException("Codigo de evento de ficha tecnica desconhecido: " + codigoLegado);
    }
}
