package br.com.fastshop.gan.comissoes.domain;

import java.math.BigDecimal;

/**
 * Resultado da divisão de comissão de automação cruzada Fast Life — equivalente a
 * {@code nComis_De}/{@code nComis_Pa} (`ger_extrvend.prg:1239-1240`). Ver
 * docs-claude/business-rules/05b-comissao-regua-extrato.md, "Comissão cruzada Fast Life".
 *
 * @param valorComissaoOrigem   {@code nComis_De} — comissão do vendedor de origem (indicação)
 * @param valorComissaoDestino  {@code nComis_Pa} — comissão do vendedor de destino (venda)
 */
public record ResultadoComissaoCruzadaAutomacao(BigDecimal valorComissaoOrigem, BigDecimal valorComissaoDestino) {
}
