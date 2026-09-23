package br.com.fastshop.gan.fiscalentrada.domain;

/**
 * Situação de uma nota de serviço no arquivo de retorno de RPS/NFS-e da prefeitura —
 * {@code NFEIMPORTA->NSITNF}. Ver {@code ImportacaoRpsService} e
 * docs-claude/business-rules/10b-controle-st-nfse-piscofins-consignacao.md, seção 2.3.
 */
public enum SituacaoNotaImportada {
    VALIDA,
    /** {@code NSITNF == "C"} no legado. */
    CANCELADA
}
