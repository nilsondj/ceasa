package br.com.fastshop.gan.fiscalentrada.domain;

/**
 * Subconjunto do domínio de {@code ERENT->TTIPDOC} (`data-model/02-fiscal-entrada-edi-compras.md`,
 * seção "Tipos de documento") efetivamente referenciado pelas regras de negócio portadas nesta
 * leva — não o domínio inteiro (a Fase 2 lista também RR, DE, D4, D5, N4, R3, TW, TJ, WB, TK, TO,
 * CQ, EU, CM, C9, 6C, 3T, T4, sem regra de negócio específica documentada ainda).
 */
public enum TipoDocumentoEntrada {
    /** Devolução de venda. */
    DV,
    /** Devolução de faturamento. */
    DF,
    /** Tipo referenciado nas regras de baixa/cancelamento de devolução, junto com DV/DF/N2/MD/R2. */
    CY,
    /** Mercadoria defeituosa. */
    MD,
    /** Nota específica de devolução/cancelamento. */
    N2,
    /** Retorno específico. */
    R2,
    /** Remessa/Retorno — alvo de `DigNFS2` para origem RM/RB/RU (módulo Trocas). */
    RR,
    /** Devolução específica — alvo de `DigNFS2` para origem R5 (módulo Trocas). */
    D5,
    /** Nota específica — alvo de `DigNFS2` para origem N3 (módulo Trocas). */
    N4,
    /** Fast Incentivos, devolução — alvo de `DigNFS2` para origem W1/W5 (módulo Trocas). */
    W2,
    /** Fast Incentivos, devolução — alvo de `DigNFS2` para origem W3 (módulo Trocas). */
    W4,
    /** Compra geral — único tipo aceito em lançamento manual de {@code Reg_NF_Estoq}. */
    CG,
    /** Aquisição geral — único tipo aceito em entrada automática (EDI) de {@code Reg_NF_Estoq}. */
    AG,
    /** Proibido de cancelamento (`canc_dev.prg`). */
    XD,
    /** Proibido de cancelamento (`canc_dev.prg`). */
    W8,
    /** Proibido de cancelamento (`canc_dev.prg`). */
    J8,
    /** Proibido de cancelamento (`canc_dev.prg`). */
    B8,
    /** Proibido de cancelamento (`canc_dev.prg`). */
    K8,
    /** Proibido de cancelamento (`canc_dev.prg`). */
    O8
}
