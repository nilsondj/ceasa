package br.com.fastshop.gan.financeiro.domain;

/**
 * Uma linha de {@code SGANGER} no legado — usuário é gerente de uma tabela de preço numa filial.
 * Ver {@code AlcadaCreditoService#calcularAlcada}.
 *
 * <p><b>Fora de escopo desta primeira versão</b>: {@code SGANGER} não foi modelada como entidade
 * persistida — quem chama {@code AlcadaCreditoService} resolve a lista de gerências do usuário
 * externamente (mesmo tipo de simplificação já feita no módulo Cadastros para perfis de acesso
 * completos {@code GANSAFETY}/{@code GANSAFEMOD}).
 */
public record GerenciaTabelaFilial(String tabela, String filial, boolean ativo) {
}
