package br.com.fastshop.gan.fiscalsaida.domain;

/**
 * {@code FRSAID->STIPDOC} — tipo de documento de saída. Ver
 * docs-claude/business-rules/02a-emissao-nfe-venda.md, "Decisão do tipo de documento fiscal a
 * emitir" e nota final da seção "Visão geral do fluxo de emissão".
 *
 * <p><b>[INFERÊNCIA]</b>: a Fase 2 não confirmou o significado exato de cada sigla com o time
 * fiscal — os valores abaixo replicam literalmente os códigos observados no código-fonte
 * (`GeraNf`, `ganlib1.prg:20288-25298`), com a interpretação mais provável por contexto. Não
 * assumir como documentação fiscal oficial sem validação.
 */
public enum TipoDocumentoFiscal {
    /** Venda normal via cupom fiscal eletrônico + DANFE. */
    VN,
    /** Venda fatura — nota fiscal completa. */
    VF,
    /** Venda matriz — nota fiscal completa. */
    VM,
    /** Documento não fiscal — "eXtra Fiscal". */
    XF,
    /** Movimento financeiro não fiscal — nunca gera XML de NFe. */
    MF,
    /** Remessa (venda futura/corporativo). */
    RM,
    /** Remessa, variante R4. */
    R4,
    /** Remessa, variante R5. */
    R5,
    /** Não esclarecido no código-fonte lido pela Fase 2. */
    N1,
    /** Não esclarecido no código-fonte lido pela Fase 2. */
    N3,
    /** Bonificação ("BONIFV"). */
    RU,
    /** Remessa, variante RB — fonte de mapeamento de tipo de devolução em
     *  {@code DigNFS2} (módulo Trocas, `trocas.prg:453-1427`), significado exato não
     *  aprofundado por esta Fase 2. */
    RB,
    /** Fast Incentivos, variante W1. */
    W1,
    /** Fast Incentivos, variante W3. */
    W3,
    /** Fast Incentivos, variante W5. */
    W5,
    /** Complemento de ICMS — emitida por `emiss_nfcompl.prg`, ferramenta de back-office, não PDV. */
    CI
}
