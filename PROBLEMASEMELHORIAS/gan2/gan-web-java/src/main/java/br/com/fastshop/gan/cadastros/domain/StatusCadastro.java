package br.com.fastshop.gan.cadastros.domain;

/**
 * Estado consolidado de bloqueio de crédito/venda de uma {@link Pessoa}.
 *
 * <p>No sistema legado GAN, quatro mecanismos independentes de bloqueio coexistiam sem uma
 * única fonte de verdade: bloqueio manual ({@code SCADGER.RBLOQ}), bloqueio automático por
 * recálculo de inadimplência ({@code RBLOQ_PG}, rotina {@code credito.prg}), reavaliação
 * SPC/Serasa ({@code RBLOQM}) e bloqueio de operação interestadual (função
 * {@code BloqVendaInterest}/{@code BloqFatInterest}/{@code BloqCliInterest} em
 * {@code ganlib4.prg}). Além disso, {@code RSTATUS} usava dois vocabulários conflitantes
 * (fluxo de fornecedor via SAP: {@code L/I/N/V/B}; bloqueio manual de cliente: {@code 'C'}),
 * com uma assimetria onde o desbloqueio manual nunca revertia {@code RSTATUS}.
 *
 * <p>Esta reescrita substitui os quatro mecanismos por um único enum, seguindo a recomendação
 * registrada em {@code docs-claude/business-rules/00-cadastros-indice.md}. O motivo do bloqueio
 * fica explícito no próprio valor, e {@link Pessoa#getMotivoBloqueio()} guarda o detalhe.
 *
 * <p><b>Pendente de validação com o time de negócio</b> antes de entrar em produção: os quatro
 * mecanismos originais podiam se sobrepor (ex.: cliente bloqueado manualmente E com pendência de
 * crédito ao mesmo tempo). Este enum assume que apenas um motivo de bloqueio é relevante por vez
 * (o mais restritivo). Confirmar se essa simplificação é aceitável.
 */
public enum StatusCadastro {
    ATIVO,
    BLOQUEADO_MANUAL,
    BLOQUEADO_CREDITO,
    BLOQUEADO_SPC_SERASA,
    BLOQUEADO_OPERACAO_INTERESTADUAL
}
