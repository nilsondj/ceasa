package br.com.fastshop.gan.trocas.domain;

/**
 * As duas rotas de emissão fiscal da NF de devolução/entrada, decididas pelo perfil fiscal do
 * cliente. Ver docs-claude/business-rules/04a-nucleo-fluxo-trocas.md, "Geração da NF de
 * devolução/entrada".
 */
public enum RotaEmissaoDevolucao {
    /** Cliente PJ contribuinte — equivalente a {@code entradaPJ()}. */
    ENTRADA_FISCAL_COMPLETA,
    /** Cliente não contribuinte (PF ou PJ não contribuinte) — equivalente a {@code DigNFS2()}. */
    NF_SERIE_2_SIMPLIFICADA
}
