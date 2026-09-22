package br.com.fastshop.gan.catalogo.domain;

/**
 * Uma violação encontrada por {@code CadastroProdutoValidator}. O {@code codigo} preserva a
 * numeração de 4 dígitos do contrato de erro do legado ({@code MDM_valida_CadProd()},
 * `libintegra.prg:11488`) para facilitar o rastreio cruzado com a documentação da Fase 2 — não
 * é um capricho de nomenclatura: no legado esse código é retornado ao sistema MDM externo como
 * parte do contrato de integração.
 */
public record ViolacaoCadastro(String codigo, String mensagem) {
}
