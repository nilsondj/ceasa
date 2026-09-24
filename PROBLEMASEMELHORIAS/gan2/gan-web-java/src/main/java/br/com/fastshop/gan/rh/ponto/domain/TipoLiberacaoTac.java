package br.com.fastshop.gan.rh.ponto.domain;

/**
 * {@code RHLIBTAC->TIPO} — só assume dois valores no código, com semânticas completamente
 * diferentes (correção em relação à Fase 1, que tratava "HEX" como variação de "TAC"). Ver
 * docs-claude/business-rules/10d-rh-ponto-eletronico-pontos-vendedor.md, seção 1.4.
 */
public enum TipoLiberacaoTac {
    /** Dispensa total da exigência de bater ponto, por filial ou por funcionário+período. */
    TAC,
    /** Libera um intervalo de horário específico para hora extra (`TAC_LiberarHE`). */
    HEX
}
