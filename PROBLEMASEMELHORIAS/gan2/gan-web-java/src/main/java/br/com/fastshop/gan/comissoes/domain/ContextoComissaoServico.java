package br.com.fastshop.gan.comissoes.domain;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Entrada da cascata de decisão {@code ComisProd()} (`ganlib2.prg:56133-56278`). Ver
 * {@code ComisProdService}.
 *
 * @param codigoProduto            código do serviço/produto vendido
 * @param valor                    valor sobre o qual a comissão incide
 * @param dataVenda                data da venda (usada nas reguas com vigência por data)
 * @param tabela                   tabela de venda (ex. checagem de exceção de seguro)
 * @param conjunto                 {@code true} quando a venda ocorre dentro de um conjunto/kit
 * @param baseCalculoConjunto      base de cálculo individualizada fora do conjunto, quando
 *                                 {@code conjunto=true} (equivalente a {@code VerBaseComissaoCJ()}
 *                                 — resolvida por quem chama; não recalculada aqui, ver nota de
 *                                 escopo em {@code ComisProdService})
 * @param vendedorM1               {@code true} se o vendedor é atendente M1 ({@code M1_ValidaVendedorM1})
 * @param percentualM1             percentual já resolvido por {@code M1_CalcPercComis("SERVICO", ...)}
 *                                 — o motor completo de comissão M1 não foi portado (ver README)
 * @param vendedorComissaoMista    {@code true} se o vendedor está em Comissão Mista vigente
 * @param percentualComissaoMista percentual já resolvido por
 *                                 {@link br.com.fastshop.gan.comissoes.service.ComissaoMistaService}
 */
public record ContextoComissaoServico(
        String codigoProduto,
        BigDecimal valor,
        LocalDate dataVenda,
        String tabela,
        boolean conjunto,
        BigDecimal baseCalculoConjunto,
        boolean vendedorM1,
        BigDecimal percentualM1,
        boolean vendedorComissaoMista,
        BigDecimal percentualComissaoMista
) {
}
