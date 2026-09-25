package br.com.fastshop.gan.fiscalentrada.domain;

import java.math.BigDecimal;

/**
 * Um item de NF dentro da conferência de carga — equivalente às colunas {@code qtdefat}/
 * {@code qtdedev}/{@code qtdedev_av} de {@code DETENTLIB} (`gan_2.prg:9522,10376-10511`). Ver
 * docs-claude/business-rules/09d-carga-doca-contabilizacao-sap.md, seção 1.5.
 */
public record ItemDivergenciaCarga(BigDecimal quantidadeFaturada, BigDecimal quantidadeDevolvida,
                                    BigDecimal quantidadeDevolvidaAvaria) {
}
