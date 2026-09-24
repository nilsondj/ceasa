package br.com.fastshop.gan.listacasamento.domain;

/**
 * {@code LSTCOBS->BSITUACAO} — ver
 * docs-claude/business-rules/11a-lista-casamento-ciclo-vida.md, seção 8.1.
 *
 * <p><b>Achado da Fase 2 preservado como decisão de design (não resolvido aqui)</b>: o valor `5`
 * tem duplo uso confirmado no legado — {@code reimpaf()} o trata como "Desativada" enquanto
 * {@code LC_BLOQUEIO()} o usa como "Bloqueada" (alternando com `1`=Ativa). Esta reescrita modela
 * um único valor, {@link #BLOQUEADA}, seguindo o mecanismo ativo e com código de leitura/escrita
 * real ({@code LC_BLOQUEIO}); ver decisão de design no README antes de assumir que os dois
 * sentidos do legado são de fato o mesmo estado de negócio.
 */
public enum StatusListaCasamento {
    /** {@code 1} — default no cadastro. */
    ATIVA,
    /** {@code 2} — aguardando o job dos "10 dias" (`lcasam_af.prg`). */
    AGUARDANDO_ENCERRAMENTO,
    /** {@code 3} — aviso de encerramento enviado (passou dos 10 dias, e-mail disparado). */
    AVISO_ENCERRAMENTO_ENVIADO,
    /** {@code 4}. */
    ENCERRADA,
    /** {@code 5}, via {@code LC_BLOQUEIO()} — ver nota da classe. */
    BLOQUEADA
}
