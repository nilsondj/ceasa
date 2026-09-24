package br.com.fastshop.gan.crm.domain;

/**
 * Canal de venda usado no filtro de extração de pesquisas de marketing/CRM (`EXTPESQ`). Ver
 * {@code FiltroExtracaoService} e
 * docs-claude/business-rules/10c-crm-correios-normativos-diversos.md, seção 1.2, "Bug 1".
 *
 * <p><b>Correção estrutural deliberada (Bug 1 confirmado na Fase 2)</b>: a tela do legado
 * (`agendaext.prg`) só oferecia 5 checkboxes de canal (Loja/Site/Televendas/Corporativo/Lista de
 * Casamento) — não existia opção para o código {@code "U"} (Automação, tabelas {@code F7_FL_*}),
 * então toda venda de automação era descartada silenciosamente, independentemente dos filtros
 * escolhidos. Aqui {@link #AUTOMACAO} é um valor de enum como qualquer outro — não há como
 * "esquecer" de oferecê-lo, ao contrário de uma lista de checkboxes hardcoded na tela.
 */
public enum CanalVenda {
    LOJA,
    SITE,
    TELEVENDAS,
    CORPORATIVO,
    LISTA_CASAMENTO,
    /** Código legado {@code "U"} — vendas de tabelas {@code F7_FL_*}. */
    AUTOMACAO
}
