package br.com.fastshop.gan.fiscalsaida.domain;

/**
 * As três regras de exclusão do ICMS da base de cálculo de PIS/COFINS ("tese do século" —
 * RE 574.706/STF, demanda DMND0001347) que coexistem no legado, escolhidas em runtime por uma
 * tabela de vigência por data ({@code VIGENCIA_R_SAI_EXC_ICMS}). Ver
 * docs-claude/business-rules/02b-calculo-impostos-nfe.md, seção 6.3.
 *
 * <p><b>Risco de compliance não resolvido nesta versão</b>: a data de corte exata de cada regra
 * está em uma tabela Oracle de produção, não no código-fonte — este enum não decide qual regra
 * vale para uma data histórica específica; quem chamar {@code BaseCalculoPisCofinsService} deve
 * resolver a regra vigente externamente (equivalente a {@code fRegra_Vigente_Atual_Sai()}) antes
 * de invocar o cálculo.
 */
public enum RegraExclusaoIcmsBasePisCofins {
    /** Regra {@code "0"} — comportamento legado: base = valor total do item, sem exclusão. */
    SEM_EXCLUSAO,
    /** Regra {@code "1"} — exclui ICMS próprio e DIFAL/Partilha (+FCP UF destino). */
    EXCLUI_ICMS_PROPRIO_E_DIFAL,
    /** Regra {@code "2"} — regra 1 + exclui também ICMS efetivo/retido (Convênio ICMS 52). */
    EXCLUI_ICMS_PROPRIO_DIFAL_E_RETIDO
}
