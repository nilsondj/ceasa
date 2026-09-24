package br.com.fastshop.gan.normativos.domain;

/**
 * Máquina de estágios de uma Circular/Boletim Normativo — {@code CESTAGIO}, domínio real
 * confirmado por grep exaustivo: apenas 4 valores, sem estágio adicional de "divulgada". Ver
 * docs-claude/business-rules/10c-crm-correios-normativos-diversos.md, seção 8.2.
 *
 * <pre>
 * ELABORADA -&gt; ENVIADA_EXCELENCIA_OPERACIONAL -&gt; AGUARDANDO_APROVADORES_TECNICOS -&gt; APROVADA
 *                                                        |
 *                                                        +-- reprovação --&gt; ELABORADA
 * </pre>
 */
public enum EstagioNorma {
    /** CESTAGIO="EL". */
    ELABORADA,
    /** CESTAGIO="EO". */
    ENVIADA_EXCELENCIA_OPERACIONAL,
    /** CESTAGIO="AT". */
    AGUARDANDO_APROVADORES_TECNICOS,
    /** CESTAGIO="AP". */
    APROVADA
}
