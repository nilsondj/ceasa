package br.com.fastshop.gan.fiscalsaida.service;

import br.com.fastshop.gan.fiscalsaida.domain.ResultadoDifalPartilha;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Service;

/**
 * DIFAL/Partilha do ICMS para vendas interestaduais a não contribuinte (EC 87/2015) — equivalente
 * a {@code CalcICMSPartilha()} (`ganlib6.prg:8591-8722`), a versão de produção — **não** a variante
 * simplificada de `duas_calc_icmspro.prg` (`My_CalcICMSPartilha`), que a Fase 2 explicitamente
 * recomenda não usar como referência de regra correta (usa diferença de alíquotas em vez de
 * diferença de valores em R$, e só diverge da versão de produção fora de casos triviais). Ver
 * docs-claude/business-rules/02b-calculo-impostos-nfe.md, seção 4.2.
 *
 * <p><b>Replicação literal da inconsistência de arredondamento já documentada (achado da correção
 * `PR34375`)</b>: {@link ResultadoDifalPartilha#valorIcmsUfDestino()} usa
 * {@link ArredondamentoFiscalService#arredondarPadrao} (`Round()` padrão — corrigido no legado
 * especificamente por rejeição SEFAZ de divergência de valor), enquanto os demais campos usam
 * {@link ArredondamentoFiscalService#truncar} (`MyRound`). Não normalizado — ver
 * {@code ArredondamentoFiscalService}.
 *
 * <p>As alíquotas/fatores de redução de base (via {@link AliquotaIcmsService}/
 * {@link FatorReducaoBaseIcmsService}) e o percentual de FCP ({@code GetPercFCP_UF}, tabela de
 * cadastro fiscal não modelada) são recebidos já resolvidos.
 */
@Service
public class CalculoDifalPartilhaService {

    private static final BigDecimal CEM = new BigDecimal("100");

    private final ArredondamentoFiscalService arredondamento;
    private final PercentualPartilhaIcmsService percentualPartilha;

    public CalculoDifalPartilhaService(ArredondamentoFiscalService arredondamento,
                                        PercentualPartilhaIcmsService percentualPartilha) {
        this.arredondamento = arredondamento;
        this.percentualPartilha = percentualPartilha;
    }

    /**
     * @param percFcp                    {@code GetPercFCP_UF()}, já resolvido
     * @param ufOrigem                   usado apenas para o ajuste específico da Bahia (item 6)
     * @param ano                        ano de emissão da NF — decide o percentual de partilha e
     *                                   se a UF remetente recebe zero (desde 2019)
     * @param produtoImune               zera todo o resultado
     * @param exclusaoPartilhaLancamargem  UF destino em {@code EXCLUSAO_PARTILHA} com
     *                                   {@code LANCAMARGEM='S'} — zera só ICMS UF destino/remetente
     * @param fcpInelegivel               {@code FCP_inelegivel_xml} — zera só o FCP
     */
    public ResultadoDifalPartilha calcular(BigDecimal valorProduto, BigDecimal valorFrete,
                                            BigDecimal aliquotaIcmsDestino, BigDecimal aliquotaIcmsInterestadual,
                                            BigDecimal fatorReducaoBaseDestino, BigDecimal fatorReducaoBaseOrigem,
                                            BigDecimal percFcp, String ufOrigem, int ano, boolean produtoImune,
                                            boolean exclusaoPartilhaLancamargem, boolean fcpInelegivel) {
        if (produtoImune) {
            return new ResultadoDifalPartilha(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        }

        BigDecimal baseCalculo = valorProduto.add(valorFrete).multiply(fatorReducaoBaseDestino);
        BigDecimal valorIcmsDestino = baseCalculo.multiply(aliquotaIcmsDestino).divide(CEM, 10, RoundingMode.HALF_UP);

        BigDecimal baseCalculoOp = valorProduto.add(valorFrete).multiply(fatorReducaoBaseOrigem);
        BigDecimal valorIcmsOp = baseCalculoOp.multiply(aliquotaIcmsInterestadual).divide(CEM, 10, RoundingMode.HALF_UP);

        BigDecimal valorDifal = valorIcmsDestino.subtract(valorIcmsOp).max(BigDecimal.ZERO);

        BigDecimal percPartilha = percentualPartilha.percentualUfDestino(ano);
        BigDecimal valorIcmsUfDestino = arredondamento.arredondarPadrao(
                valorDifal.multiply(percPartilha).divide(CEM, 10, RoundingMode.HALF_UP), 2);

        BigDecimal valorIcmsUfRemetente = percentualPartilha.partilhaIntegralParaDestino(ano)
                ? BigDecimal.ZERO
                : arredondamento.truncar(valorDifal.subtract(valorIcmsUfDestino), 2);

        BigDecimal valorFcpUfDestino;
        if ("BA".equals(ufOrigem) && percFcp.signum() > 0 && baseCalculo.signum() == 0) {
            valorFcpUfDestino = valorProduto.add(valorFrete).multiply(percFcp).divide(CEM, 10, RoundingMode.HALF_UP);
        } else {
            valorFcpUfDestino = baseCalculo.multiply(percFcp).divide(CEM, 10, RoundingMode.HALF_UP);
        }
        valorFcpUfDestino = arredondamento.truncar(valorFcpUfDestino, 2);

        if (exclusaoPartilhaLancamargem) {
            valorIcmsUfDestino = BigDecimal.ZERO;
            valorIcmsUfRemetente = BigDecimal.ZERO;
        }
        if (fcpInelegivel) {
            valorFcpUfDestino = BigDecimal.ZERO;
        }

        return new ResultadoDifalPartilha(arredondamento.truncar(valorDifal, 2), valorIcmsUfDestino,
                valorIcmsUfRemetente, valorFcpUfDestino);
    }
}
