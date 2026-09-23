package br.com.fastshop.gan.financeiro.domain;

import java.util.Set;

/**
 * Alçada de liberação de crédito de um usuário — conjunto de tabelas de preço e filiais para as
 * quais ele pode liberar crédito. {@code "TT"} em qualquer um dos conjuntos significa acesso
 * irrestrito (equivalente ao literal {@code "TT"} do legado). Ver
 * {@code AlcadaCreditoService#calcularAlcada} e
 * docs-claude/business-rules/07a-contas-receber-liberacao-credito.md, seção "Quem pode liberar".
 */
public record AlcadaCredito(Set<String> tabelas, Set<String> filiais) {

    private static final String TODAS = "TT";

    public static AlcadaCredito vazia() {
        return new AlcadaCredito(Set.of(), Set.of());
    }

    public static AlcadaCredito irrestrita() {
        return new AlcadaCredito(Set.of(TODAS), Set.of(TODAS));
    }

    public boolean permiteTabela(String tabela) {
        return tabelas.contains(TODAS) || tabelas.contains(tabela);
    }

    public boolean permiteFilial(String filial) {
        return filiais.contains(TODAS) || filiais.contains(filial);
    }
}
