package br.com.fastshop.gan.parametros.precotabela.domain;

import java.math.BigDecimal;

/**
 * Entrada de {@code RecalculoPrecoService} — equivalente aos parâmetros/estado consultado por
 * {@code rtabelaE(nProc, ppll, lAlteraReg, nCustoR, lPAF, lFromRevTbe)}
 * (`ganlib6.prg:10073-10381`). Ver docs-claude/business-rules/08b-tabela-preco-celular.md, seção
 * "O motor central de recálculo: rtabelaE".
 *
 * <p>Os componentes fiscais/de markup ({@link #aliquotaIcms}, {@link #percentualPis}, {@link
 * #percentualCofins}, {@link #percentualBljp}, {@link #percentualBlja}, {@link #percentualBadm},
 * {@link #percentualGanho}, {@link #percentualAdicional}) e a taxa de juros ({@link
 * #taxaJurosPeriodo}) são recebidos já resolvidos pelo chamador — dependem de tabelas auxiliares
 * ({@code FTABFT}, {@code TCPG_VEN}, {@code aicm()}/{@code abc_icm()} por UF) fora do escopo desta
 * primeira versão (ver README). {@link #comissaoVendedor} é resolvido via
 * {@code RegraComissaoTabelaPrecoService} pelo chamador, não recalculado internamente.
 *
 * @param custoReposicao       custo de reposição do produto ({@code RetCustoReposicao()})
 * @param comissaoVendedor     percentual de comissão já resolvido ({@code BCOMISV})
 * @param aliquotaIcms         {@code BALIQICM} — zero para serviço fora de {@code _srv_automacao}
 * @param percentualPis        {@code bpis}
 * @param percentualCofins     {@code bconfins}
 * @param percentualBljp       {@code bljp} (percentual de {@code FTABFT})
 * @param percentualBlja       {@code blja} (percentual de {@code FTABFT})
 * @param percentualBadm       {@code badm} (percentual de {@code FTABFT})
 * @param percentualGanho      {@code bgn} — markup de ganho
 * @param percentualAdicional  {@code badd} — percentual adicional livre
 * @param taxaJurosPeriodo     {@code bjur} — usada no piso de preço das filiais 75/76
 * @param taxaPromocional      taxa usada para {@code BPRPROM = BPROM_JRS / taxaPromocional}, ou
 *                             {@code null} quando não há promoção vigente/futura
 * @param nProc                {@code 1}=tela, {@code 2}=lote/confmatpr, {@code 3}=rajada — controla
 *                             quando {@code BPRECO1} é recalculado (ver item 7 da seção "rtabelaE")
 * @param tabelaDeLoja         {@code FCADTAB->TNEG=='LJ'}
 * @param lote                 {@code ppll} — recálculo em lote
 * @param aprovadorLogado      login de quem está gravando, usado quando a aprovação fica pendente
 */
public record ContextoRecalculoPreco(
        BigDecimal custoReposicao,
        BigDecimal comissaoVendedor,
        BigDecimal aliquotaIcms,
        BigDecimal percentualPis,
        BigDecimal percentualCofins,
        BigDecimal percentualBljp,
        BigDecimal percentualBlja,
        BigDecimal percentualBadm,
        BigDecimal percentualGanho,
        BigDecimal percentualAdicional,
        BigDecimal taxaJurosPeriodo,
        BigDecimal taxaPromocional,
        int nProc,
        boolean tabelaDeLoja,
        boolean lote,
        String aprovadorLogado
) {
}
