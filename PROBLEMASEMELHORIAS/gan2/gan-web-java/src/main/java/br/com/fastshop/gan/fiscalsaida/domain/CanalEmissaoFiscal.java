package br.com.fastshop.gan.fiscalsaida.domain;

/**
 * Canal de emissão do documento fiscal de uma venda — ver
 * docs-claude/business-rules/02a-emissao-nfe-venda.md, "Decisão do tipo de documento fiscal a
 * emitir". Ordem de prioridade testada no legado: NFC-e → SAT → MFE (com contingência NFC-e) →
 * MFE puro → ECF legado → NF-e completa (`caixa_lib.prg:18410-18420`).
 */
public enum CanalEmissaoFiscal {
    NFCE,
    SAT,
    MFE,
    ECF_LEGADO,
    /** NF-e completa (modelo 55, DANFE impresso) — "Venda Normal"/"Via Impressa". */
    NFE_COMPLETA
}
