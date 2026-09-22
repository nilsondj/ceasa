package br.com.fastshop.gan.trocas.domain;

/**
 * Corresponde a {@code FTROCAS.RTIP_TROCA} no legado (10 valores, 1-10) — ver
 * docs-claude/business-rules/04a-nucleo-fluxo-trocas.md ("Tipos de ficha (RTIP) e subtipos").
 * O código legado (1-10) fica em {@link #codigoLegado} só para rastreabilidade com a
 * documentação da Fase 2; a reescrita nunca deve comparar contra o inteiro diretamente.
 */
public enum SubtipoTroca {
    TROCA_NF_NAO_EXPEDIDA(1, TipoFicha.TROCA, false, false),
    TROCA_ENTREGA_NESTA_UNIDADE(2, TipoFicha.TROCA, false, false),
    TROCA_COM_COLETA(3, TipoFicha.TROCA, true, false),
    CANCELAMENTO_NF_NAO_EXPEDIDA(4, TipoFicha.CANCELAMENTO, false, false),
    CANCELAMENTO_ENTREGA_NESTA_UNIDADE(5, TipoFicha.CANCELAMENTO, false, false),
    CANCELAMENTO_COM_COLETA(6, TipoFicha.CANCELAMENTO, true, false),
    DEVOLUCAO_NO_ATO_ENTREGA(7, TipoFicha.DEVOLUCAO, false, false),
    DEVOLUCAO_TROCA_NOTA_FISCAL(8, TipoFicha.DEVOLUCAO, false, false),
    TROCA_MERCADORIA_NAO_RETIRADA(9, TipoFicha.TROCA, false, true),
    CANCELAMENTO_MERCADORIA_NAO_RETIRADA(10, TipoFicha.CANCELAMENTO, false, true);

    private final int codigoLegado;
    private final TipoFicha tipoFicha;
    private final boolean comColeta;
    private final boolean mercadoriaNaoRetirada;

    SubtipoTroca(int codigoLegado, TipoFicha tipoFicha, boolean comColeta, boolean mercadoriaNaoRetirada) {
        this.codigoLegado = codigoLegado;
        this.tipoFicha = tipoFicha;
        this.comColeta = comColeta;
        this.mercadoriaNaoRetirada = mercadoriaNaoRetirada;
    }

    public int codigoLegado() {
        return codigoLegado;
    }

    public TipoFicha tipoFicha() {
        return tipoFicha;
    }

    /** Dispara geração de Ordem de Retirada de Mercadoria (ver {@code OrdemColetaService}). */
    public boolean comColeta() {
        return comColeta;
    }

    /** Subtipos 9/10 — exigem NF do mesmo dia e proíbem troca/cancelamento parcial. */
    public boolean mercadoriaNaoRetirada() {
        return mercadoriaNaoRetirada;
    }
}
