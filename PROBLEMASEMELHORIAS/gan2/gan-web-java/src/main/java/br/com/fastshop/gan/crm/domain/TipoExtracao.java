package br.com.fastshop.gan.crm.domain;

/**
 * Tipo de extração de dados para pesquisa de marketing/CRM — {@code EXTPESQ->FTIPOPESQ}. Ver
 * docs-claude/business-rules/10c-crm-correios-normativos-diversos.md, seção 1.1.
 */
public enum TipoExtracao {
    /** {@code "P"} — Notas de Faturamento (Produtos), fonte {@code VMBASE}. */
    FATURAMENTO_PRODUTOS,
    /** {@code "A"} — Notas de Faturamento (Produtos e Serviços), fonte {@code VMBASE}. */
    FATURAMENTO_PRODUTOS_SERVICOS,
    /** {@code "E"} — Notas de Expedição (Produtos), fonte {@code FRSAID}+{@code FRSCOMP}. */
    EXPEDICAO_PRODUTOS,
    /** {@code "F"} — Notas de Expedição (Produtos e Serviços), fonte {@code FRSAID}+{@code FRSCOMP}
     *  e {@code VMBASE} (passe adicional de serviços). */
    EXPEDICAO_PRODUTOS_SERVICOS,
    /** {@code "S"} — Apenas Serviços, fonte {@code VMBASE}. */
    APENAS_SERVICOS,
    /** {@code "L"} — Lista de Casamento, fonte {@code LSTCOBS}. */
    LISTA_CASAMENTO,
    /** {@code "O"} — Ocorrências CRM, fonte {@code CHAMADOCRM}. */
    OCORRENCIAS_CRM
}
