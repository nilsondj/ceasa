package br.com.fastshop.gan.parametros.celular.service;

/**
 * Resolve a existência de referências externas à importação de preço de celular — {@code
 * FCADTAB} (tabela de venda), {@code MAT}/{@code ECADMAT} (produto) e {@code TCPG_VEN} (condição
 * de pagamento) não são modeladas neste módulo (fora do escopo de Preços/Frete/Parâmetros), então
 * quem chama {@link ImportacaoPrecoCelularService} resolve essas checagens.
 */
public interface VerificadorReferenciasExternasPreco {

    boolean tabelaVendaExiste(String tabela);

    boolean produtoExiste(String codigoProduto);

    boolean condicaoPagamentoExiste(String condicaoPagamento);
}
