package br.com.fastshop.gan.trocas.service;

/**
 * Sinais de contexto que {@code RegraElegibilidadeService} precisa mas que não pertencem ao
 * {@code Troca} em si — equivalentes a condições consultadas em outras tabelas/módulos pelo
 * legado ({@code trocas.prg}) no momento de {@code tr_regra_troca()}.
 *
 * @param isListaCasamento       pedido/NF é de Lista de Casamento (RTAB=="LC")
 * @param retiradoPorConvidados  para Lista de Casamento: produto foi retirado pelos próprios
 *                               convidados (FCPED_AT->CRETIRA contém "RETIRA")
 * @param produtoNoEstadoSemDefeitoConfirmado produto vendido "no Estado"/mostruário, sem
 *                               defeito confirmado (nunca aceita troca)
 * @param trocaParcial           algum item selecionado tem quantidade diferente do saldo
 *                               disponível (EhTrocaParcial() no legado)
 * @param nfMesmoDia             a NF de origem é do mesmo dia corrente
 * @param linhaBranca            produto é de linha branca (isento da exigência de lacre/
 *                               embalagem em alguns casos)
 * @param notaTipoRu             NF de origem é do tipo "RU" (isento da exigência de lacre/
 *                               embalagem, mesma exceção do legado)
 */
public record ContextoAvaliacao(
        boolean isListaCasamento,
        boolean retiradoPorConvidados,
        boolean produtoNoEstadoSemDefeitoConfirmado,
        boolean trocaParcial,
        boolean nfMesmoDia,
        boolean linhaBranca,
        boolean notaTipoRu
) {
}
