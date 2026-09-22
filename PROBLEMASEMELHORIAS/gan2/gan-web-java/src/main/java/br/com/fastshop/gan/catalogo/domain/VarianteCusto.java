package br.com.fastshop.gan.catalogo.domain;

/**
 * Equivalente ao parâmetro {@code cTipo} de {@code RetCustoReposicao()} no legado
 * (`ganlib5.prg:17605`, comentário literal do autor: {@code "R=reposicao / J=com juros /
 * A=com AVP"}). Ver docs-claude/business-rules/06c-custo-reposicao-preco.md.
 *
 * <p><b>Não portado nesta primeira versão:</b> a variante "bonificada" (sufixo {@code _BNF}
 * no legado, usada por um Centro de Distribuição com regime fiscal diferenciado) — o próprio
 * achado 🔴 da Fase 2 documenta que a regra de elegibilidade a essa variante foi comentada no
 * legado e substituída por {@code .T.} incondicional (`ganlib5.prg:17657`), um forte candidato
 * a bug/regressão não documentada. Portar essa variante exigiria antes confirmar com o time de
 * precificação qual é a regra correta — não replicada aqui.
 */
public enum VarianteCusto {
    /** Custo nominal do pedido de compra, ou deflacionado por AVP quando a régua correspondente
     *  está ligada — ver {@code CustoReposicaoService#calcularCustoPresente}. */
    PRESENTE,
    /** Sempre deflacionado pelo fator de juros do pedido de compra ("a valor presente"). */
    AVP,
    /** Custo presente inflado pelo fator de giro/dias médios em estoque. */
    COM_JUROS
}
