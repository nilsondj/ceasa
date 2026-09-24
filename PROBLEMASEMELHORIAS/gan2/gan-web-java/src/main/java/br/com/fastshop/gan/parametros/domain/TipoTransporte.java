package br.com.fastshop.gan.parametros.domain;

/**
 * {@code TIPTRANSP} — terceiro componente da chave de busca em {@link TabelaFrete}, resolvido por
 * {@code DeterminacaoTipoTransporteService} (equivalente a {@code FindTipTransp()}). Ver
 * docs-claude/business-rules/08c-frete-agendamento-entrega.md, seção 1.3.
 */
public enum TipoTransporte {
    /** Frota Própria — a transportadora do pedido é a própria Fast Shop. */
    FP,
    /** Frota Terceira Courier — atende capital/grandes centros. */
    FTC,
    /** Frota Terceira Transportada — interior/território. */
    FTT
}
