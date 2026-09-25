package br.com.fastshop.gan.fiscalentrada.domain;

/**
 * Os fluxos/rotinas de origem de uma entrada fiscal — a chave real da decisão
 * {@code ERECOMP} vs {@code EREMAT_CP} (ver {@link TipoRegistroEntrada} e
 * {@code DecisaoRegistroFiscalEntradaService}). Ver
 * docs-claude/business-rules/09a-notas-fiscais-entrada.md, seção 4 ("ERECOMP vs EREMAT_CP").
 */
public enum OrigemEntradaFiscal {
    /** Fluxo padrão de compra/devolução (`Reg_NF_Estoq`, `EST7_1A`/`EST7_1B`, EDI de compra). */
    FLUXO_PADRAO_COMPRA_DEVOLUCAO,
    /** Menu manual "somente livros fiscais" (`EST7_1F`, controle de acesso próprio por régua). */
    MENU_MANUAL_LIVRO_FISCAL,
    /** Retorno de armazém (`TTIPDOC = "R0"`). */
    RETORNO_ARMAZEM,
    /** Frete separado / conhecimento de frete (`TTIPDOC = "FR"`). */
    FRETE_SEPARADO,
    /** Conhecimento de transporte (CT-e). */
    CONHECIMENTO_TRANSPORTE,
    /** Importação automática de NF via XML. */
    IMPORTACAO_XML_AUTOMATICA,
    /** Integração com TMS (Transport Management System). */
    INTEGRACAO_TMS
}
