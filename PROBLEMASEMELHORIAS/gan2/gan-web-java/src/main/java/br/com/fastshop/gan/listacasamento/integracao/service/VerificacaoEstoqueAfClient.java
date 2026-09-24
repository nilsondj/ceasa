package br.com.fastshop.gan.listacasamento.integracao.service;

/**
 * Porta para {@code Verifica_estoque_AF()} (`internet.prg`, chamada em `internet.prg:5464`) — decide
 * se uma AF solicitada pelo site pode ser atendida por estoque disponível, inclusive cross-CD. Ver
 * docs-claude/business-rules/11b-lista-casamento-integracao-site-servicos.md, seção 3, passo 4, e
 * ponto de validação humana #5.
 *
 * <p><b>Sem implementação nesta versão</b> — a função legada não foi lida em profundidade pela Fase 2
 * (fora do escopo daquele levantamento) e depende de lógica de disponibilidade cross-CD já coberta
 * pelo módulo de Estoque; uma implementação real deve delegar a esse módulo (ver README).
 */
public interface VerificacaoEstoqueAfClient {

    boolean temEstoqueDisponivel(String codigoProduto, String filial);
}
