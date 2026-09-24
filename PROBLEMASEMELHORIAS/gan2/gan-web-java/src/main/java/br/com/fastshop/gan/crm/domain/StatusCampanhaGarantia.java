package br.com.fastshop.gan.crm.domain;

/**
 * {@code EDADOSINP->MSTATUS} — status de uma campanha de marketing vinculada a certificado de
 * garantia/serviço estendido, confirmado em {@code GravaGY()} (`ganlib3.prg:2333`). Ver
 * {@code CampanhaGarantiaService} e
 * docs-claude/business-rules/10c-crm-correios-normativos-diversos.md, seção 4.2.
 */
public enum StatusCampanhaGarantia {
    /** {@code "F"} — Venda Futura. */
    VENDA_FUTURA,
    /** {@code "I"} — Venda efetivada (nota tipo VM/RM). */
    VENDA_EFETIVADA,
    /** {@code "D"} — Devolução de Venda Futura. */
    DEVOLUCAO_VENDA_FUTURA,
    /** {@code "C"} — Devolução/Cancelamento de venda efetivada. */
    DEVOLUCAO_CANCELAMENTO
}
