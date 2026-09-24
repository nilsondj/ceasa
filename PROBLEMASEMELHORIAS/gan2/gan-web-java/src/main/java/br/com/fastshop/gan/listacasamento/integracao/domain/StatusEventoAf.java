package br.com.fastshop.gan.listacasamento.integracao.domain;

/**
 * Códigos de status gravados em {@code LSTSTATUS} por {@code GravaStatusAF()}
 * (`ganlib3.prg:1115-1165`). Ver docs-claude/business-rules/11b-lista-casamento-integracao-site-servicos.md,
 * seção 2.1.
 *
 * <p><b>Decisão de design</b>: a Fase 2 (§5.4) aponta que o requisito RFS36835 (2019) já marcava os
 * códigos {@link #NF_REMESSA_EMITIDA}, {@link #NF_REMESSA_DESPACHADA}, {@link #DEVOLUCAO_REMESSA} e
 * {@link #NOTA_DEVOLVIDA} como candidatos a descarte ("Descartar"), sem que a remoção tenha de fato
 * ocorrido em produção nos mais de 5 anos seguintes. Esta versão replica os 9 códigos encontrados no
 * código de negócio ativo, sem omitir nenhum — decidir quais ainda são consumidos pelo site é uma
 * validação de negócio pendente (ver README), não uma decisão técnica desta reescrita.
 */
public enum StatusEventoAf {

    /** AF confirmada — {@code EfetivarAF()}, `ganlib3.prg:1060`. */
    CONFIRMADA("1"),
    /** NF de remessa emitida. */
    NF_REMESSA_EMITIDA("2"),
    /** NF de remessa despachada. */
    NF_REMESSA_DESPACHADA("3"),
    /** NF de remessa entregue. */
    NF_REMESSA_ENTREGUE("4"),
    /** AF cancelada por indisponibilidade de entrega/instalação — `ganlib3.prg:755`. */
    CANCELADA_INDISPONIBILIDADE_ENTREGA_INSTALA("5"),
    /** AF cancelada por falta de pack, somente quando a origem é o site — `ganlib3.prg:834` e outros. */
    CANCELADA_FALTA_PACK("6"),
    /** Devolução de remessa (nota D5/RR/N4) associada à AF. */
    DEVOLUCAO_REMESSA("8"),
    /** Nota fiscal VF/MF devolvida. */
    NOTA_DEVOLVIDA("9"),
    /** AF cancelada pelos noivos no site — {@code EfetivarAF()} com {@code cOrigem="E"}, `ganlib3.prg:600`. */
    CANCELADA_PELOS_NOIVOS("11");

    private final String codigo;

    StatusEventoAf(String codigo) {
        this.codigo = codigo;
    }

    public String getCodigo() {
        return codigo;
    }

    public static StatusEventoAf porCodigo(String codigo) {
        for (StatusEventoAf status : values()) {
            if (status.codigo.equals(codigo)) {
                return status;
            }
        }
        throw new IllegalArgumentException("Codigo de status de AF desconhecido: " + codigo);
    }
}
