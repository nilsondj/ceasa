package br.com.fastshop.gan.parametros.precotabela.domain;

/**
 * Mapeia a "rua" de posição física de estoque para a sub-tabela {@code BFILIAL} equivalente de
 * {@code FTABPR}. Ver docs-claude/business-rules/08b-tabela-preco-celular.md, seção
 * {@code gertb_mp.prg}, item 3.
 */
public enum RuaEstoque {

    /** "P" — No Estado. */
    P("75"),
    /** "M" — Mostruário. */
    M("76"),
    /** "Q" — Danificado. */
    Q("77");

    private final String bfilial;

    RuaEstoque(String bfilial) {
        this.bfilial = bfilial;
    }

    public String getBfilial() {
        return bfilial;
    }
}
