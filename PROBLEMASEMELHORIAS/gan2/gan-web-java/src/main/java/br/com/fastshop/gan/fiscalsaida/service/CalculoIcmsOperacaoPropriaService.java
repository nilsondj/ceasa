package br.com.fastshop.gan.fiscalsaida.service;

import br.com.fastshop.gan.fiscalsaida.domain.ResultadoIcmsOperacaoPropria;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Service;

/**
 * Base de cálculo e valor do ICMS da operação própria (item de venda) — equivalente ao núcleo de
 * `ganlib1.prg:59990-60138` (replicado com pequenas variações em `ganlib1.prg:14978-15048/
 * 17024-17182/22064-22357` — esta classe implementa uma única versão consolidada, não as 3
 * cópias). Ver docs-claude/business-rules/02b-calculo-impostos-nfe.md, seções 2.3 e 2.4.
 *
 * <p>Usa {@link ArredondamentoFiscalService#truncar} (equivalente a {@code MyRound}), não
 * arredondamento padrão — a Fase 2 (seção 11) documenta que "praticamente todo o bloco" de
 * cálculo de ICMS usa truncamento, não o {@code Round()} matemático nativo.
 *
 * <p><b>Fora desta versão</b> (ver README): a redução adicional de base para venda de ativo usado
 * na filial Paraíba (CD 14, tipos {@code TI}/{@code VI}) — o percentual {@code nRedAtivo} não foi
 * localizado pela Fase 2; exposta separadamente em {@link #aplicarReducaoAtivoUsadoParaiba} para
 * quem tiver o percentual confirmado, não aplicada automaticamente.
 */
@Service
public class CalculoIcmsOperacaoPropriaService {

    private final ArredondamentoFiscalService arredondamento;

    public CalculoIcmsOperacaoPropriaService(ArredondamentoFiscalService arredondamento) {
        this.arredondamento = arredondamento;
    }

    /**
     * @param incluirIpiNaBase {@code true} quando o comprador é pessoa física ou a condição
     *                         {@code pvh5} se aplica — a base do ICMS passa a incluir o IPI
     *                         destacado (art. 155 §2º XI CF/88: o IPI só é excluído da base do
     *                         ICMS entre contribuintes destinado a comercialização/industrialização)
     */
    public ResultadoIcmsOperacaoPropria calcular(BigDecimal valorProduto, BigDecimal despesaServico,
                                                  BigDecimal freteItem, BigDecimal aliquotaIcms,
                                                  BigDecimal fatorReducaoBase, boolean incluirIpiNaBase,
                                                  BigDecimal aliquotaIpi) {
        if (aliquotaIcms.signum() == 0) {
            return new ResultadoIcmsOperacaoPropria(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        }

        BigDecimal fatorIpi = incluirIpiNaBase
                ? BigDecimal.ONE.add(aliquotaIpi.divide(new BigDecimal("100"), 6, RoundingMode.HALF_UP))
                : BigDecimal.ONE;

        BigDecimal baseIcms = arredondamento.truncar(
                valorProduto.add(despesaServico).multiply(fatorIpi).multiply(fatorReducaoBase), 2);
        BigDecimal baseIcmsFrete = arredondamento.truncar(freteItem.multiply(fatorIpi).multiply(fatorReducaoBase), 2);

        BigDecimal valorIcms = arredondamento.truncar(
                baseIcms.multiply(aliquotaIcms).divide(new BigDecimal("100"), 6, RoundingMode.HALF_UP), 2);
        BigDecimal valorIcmsFrete = arredondamento.truncar(
                baseIcmsFrete.multiply(aliquotaIcms).divide(new BigDecimal("100"), 6, RoundingMode.HALF_UP), 2);

        return new ResultadoIcmsOperacaoPropria(baseIcms, valorIcms, baseIcmsFrete, valorIcmsFrete);
    }

    /**
     * Devoluções (RR/DV) — o ICMS não é recalculado do zero, é replicado proporcionalmente a
     * partir da NF de venda original. Ver seção 2.4.
     *
     * @param devolucaoIntegral   {@code true} quando o tipo de documento não é RR/DV nem está na
     *                            régua {@code _DV_SEM_FRETE_NOICMS} — devolve o valor integral da
     *                            NF original, sem proporcionalizar
     * @param semFreteNoIcms      régua {@code _DV_SEM_FRETE_NOICMS} — zera o ICMS de frete
     */
    public ResultadoIcmsOperacaoPropria calcularParaDevolucao(BigDecimal icmsItemNotaOriginal,
                                                               BigDecimal icmsFreteItemNotaOriginal,
                                                               BigDecimal quantidadeNotaOriginal,
                                                               BigDecimal quantidadeDevolvida,
                                                               boolean devolucaoIntegral, boolean semFreteNoIcms) {
        if (devolucaoIntegral) {
            return new ResultadoIcmsOperacaoPropria(null, icmsItemNotaOriginal, null, icmsFreteItemNotaOriginal);
        }
        BigDecimal proporcao = quantidadeDevolvida.divide(quantidadeNotaOriginal, 10, RoundingMode.HALF_UP);
        BigDecimal icmsProporcional = icmsItemNotaOriginal.multiply(proporcao);
        BigDecimal icmsFreteProporcional = semFreteNoIcms ? BigDecimal.ZERO
                : icmsFreteItemNotaOriginal.multiply(proporcao);
        return new ResultadoIcmsOperacaoPropria(null, icmsProporcional, null, icmsFreteProporcional);
    }

    /**
     * Redução adicional de base para venda de ativo usado (filial Paraíba/CD 14, tipos
     * {@code TI}/{@code VI}) — {@code nBaseIcm -= nBaseIcm * (nRedAtivo/100)}. Não chamada
     * automaticamente por {@link #calcular}; ver nota de escopo da classe.
     */
    public BigDecimal aplicarReducaoAtivoUsadoParaiba(BigDecimal baseIcms, BigDecimal percentualReducaoAtivo) {
        BigDecimal reducao = baseIcms.multiply(percentualReducaoAtivo)
                .divide(new BigDecimal("100"), 6, RoundingMode.HALF_UP);
        return baseIcms.subtract(reducao);
    }
}
