package br.com.fastshop.gan.crm.domain;

/**
 * Ação do filtro "Pesquisas Anteriores" de uma extração `EXTPESQ` — para uma pesquisa já enviada
 * anteriormente, decide se o cliente que a recebeu num período deve ser incluído ou excluído da
 * nova extração. Ver {@code FiltroExtracaoService} e
 * docs-claude/business-rules/10c-crm-correios-normativos-diversos.md, seção 1.2, "Bug 2".
 */
public enum AcaoPesquisaAnterior {
    /** Incluir <b>somente</b> quem recebeu a pesquisa referenciada dentro do período. */
    LISTAR,
    /** Excluir quem recebeu a pesquisa referenciada dentro do período. */
    NAO_LISTAR
}
