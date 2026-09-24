package br.com.fastshop.gan.parametros.domain;

/**
 * {@code FCARPED->CFRET} — domínio de 3 valores sem documentação explícita no legado
 * [INFERÊNCIA da Fase 2]: {@code "0"}/{@code "2"} parecem significar "Fast Shop calcula e cobra o
 * frete", {@code "1"} significa "transportadora cobra do cliente no ato da entrega, sem
 * intermediação da Fast Shop". Ver docs-claude/business-rules/08c-frete-agendamento-entrega.md,
 * seção 1.4.
 */
public enum CodigoFrete {
    ZERO,
    UM,
    DOIS;

    public boolean fastShopCalculaECobra() {
        return this == ZERO || this == DOIS;
    }

    public boolean transportadoraCobraNaEntrega() {
        return this == UM;
    }
}
