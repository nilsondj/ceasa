package br.com.fastshop.gan.trocas.domain;

/**
 * Corresponde a {@code FTROCAS.RFLAG} no legado — ver
 * docs-claude/business-rules/04a-nucleo-fluxo-trocas.md ("Status da ficha (RFLAG)").
 *
 * <p>Mapeamento para o valor de um único caractere do legado (mantido aqui só como
 * documentação, a reescrita nunca compara contra o char):
 * <pre>
 * ""/P -> EM_PROCESSO     E -> SEM_EMBALAGEM        A -> ABERTO
 * M -> LACRADO_MAIS_45_DIAS   L -> LIBERADA          C -> AGUARDANDO_COLETA
 * O -> AGUARDANDO_CONFERENCIA F -> FINALIZADA        N -> BLOQUEADA
 * </pre>
 *
 * <p>{@code EM_PROCESSO}, {@code SEM_EMBALAGEM}, {@code ABERTO} e
 * {@code LACRADO_MAIS_45_DIAS} são todos estados "livre de bloqueio, mas ainda pendente de
 * aprovação explícita" no legado — os três últimos adicionam cobrança de taxa administrativa/
 * tributos (ver {@code TaxaAdministrativaService}). Só {@code LIBERADA} em diante representa
 * uma ficha efetivamente aprovada.
 */
public enum StatusFicha {
    EM_PROCESSO,
    SEM_EMBALAGEM,
    ABERTO,
    LACRADO_MAIS_45_DIAS,
    LIBERADA,
    AGUARDANDO_COLETA,
    AGUARDANDO_CONFERENCIA,
    FINALIZADA,
    BLOQUEADA
}
