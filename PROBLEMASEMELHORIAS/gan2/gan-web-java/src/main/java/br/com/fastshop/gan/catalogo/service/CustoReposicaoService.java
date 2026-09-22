package br.com.fastshop.gan.catalogo.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Service;

/**
 * Equivalente ao núcleo de cálculo de custo de reposição de {@code rcusto.prg}/{@code rpreco.prg}
 * (fórmulas idênticas nos dois arquivos — ver achado da Fase 2 sobre a relação entre eles) e ao
 * consumo em {@code RetCustoReposicao()} (`ganlib5.prg:17605`). Ver
 * docs-claude/business-rules/06c-custo-reposicao-preco.md, seção "Variantes de custo de
 * reposição em MAT — significado confirmado".
 *
 * <p><b>Deliberadamente fora desta primeira versão</b> (ver Javadoc de {@link
 * br.com.fastshop.gan.catalogo.domain.VarianteCusto} e README do módulo):
 * <ul>
 *   <li>A variante "bonificada" (CDPB) — regra de elegibilidade comentada no legado e
 *       substituída por verdadeiro incondicional, candidato a bug não confirmado.</li>
 *   <li>A ponderação multi-entrada de {@code ec_ere} (várias notas de compra recentes) — este
 *       serviço assume que o chamador já calculou o custo unitário base de uma entrada (ou já
 *       fez a ponderação), não varre documentos fiscais.</li>
 *   <li>As tarefas de manutenção exclusivas de {@code rpreco.prg} (gestão automática de
 *       {@code M_OLD} por inatividade, alerta de divergência de IPI, sanitização de contadores)
 *       — não são cálculo de custo em si.</li>
 * </ul>
 */
@Service
public class CustoReposicaoService {

    private static final int ESCALA = 4;

    /**
     * Custo "presente" — equivalente a {@code nVl_Cus} em `rcusto.prg:252-254`. Nominal (valor
     * de face do pedido de compra) quando a régua AVP não está ligada; deflacionado pelo fator
     * de juros da condição de pagamento quando está — mesma fonte usada por
     * {@link #calcularCustoAvp}, mas aplicada condicionalmente.
     *
     * @param valorUnitario     valor unitário do pedido de compra
     * @param percentualDesconto desconto do fornecedor, em pontos percentuais (0-100)
     * @param frete             valor de frete rateado, já na mesma unidade de {@code valorUnitario}
     * @param fatorJurosOc      fator de juros embutido na condição de pagamento negociada
     *                          (ex.: 1.05 para 5% de juros); ignorado se {@code avpLigado} for falso
     * @param avpLigado         equivalente à régua {@code _TEMAVP} do legado
     */
    public BigDecimal calcularCustoPresente(BigDecimal valorUnitario, BigDecimal percentualDesconto,
                                             BigDecimal frete, BigDecimal fatorJurosOc, boolean avpLigado) {
        BigDecimal base = custoBase(valorUnitario, percentualDesconto, frete);
        BigDecimal divisor = avpLigado ? fatorJurosOc : BigDecimal.ONE;
        return base.divide(divisor, ESCALA, RoundingMode.HALF_UP);
    }

    /**
     * Custo "a valor presente" (AVP) — equivalente a {@code nVl_Cus_AVP}
     * (`rcusto.prg:252-254`). Sempre deflacionado pelo fator de juros da condição de pagamento,
     * independente de qualquer régua — ao contrário de {@link #calcularCustoPresente}.
     */
    public BigDecimal calcularCustoAvp(BigDecimal valorUnitario, BigDecimal percentualDesconto,
                                        BigDecimal frete, BigDecimal fatorJurosOc) {
        BigDecimal base = custoBase(valorUnitario, percentualDesconto, frete);
        return base.divide(fatorJurosOc, ESCALA, RoundingMode.HALF_UP);
    }

    /**
     * Custo "com juros" (MREPS) — equivalente a {@code repl mreps with mvprep * vii}
     * (`rpreco.prg:3290,3364`): o custo presente inflado pelo fator de juros de carregamento de
     * estoque (baseado nos dias médios de giro do produto).
     */
    public BigDecimal calcularCustoComJuros(BigDecimal custoPresente, BigDecimal fatorGiroEstoque) {
        return custoPresente.multiply(fatorGiroEstoque).setScale(ESCALA, RoundingMode.HALF_UP);
    }

    /**
     * Rede de segurança contra custo consolidado zerado/inválido — equivalente à regra
     * encontrada de forma independente em `rpreco.prg:1296-1317` e `revetb.prg:621-624`: quando
     * o custo "presente" recém-calculado é {@code <= 1} (zerado ou claramente inválido), usa o
     * custo retido da última entrada individual em vez de deixar o produto sem custo válido.
     *
     * @return {@code custoPresenteAtual} se for válido (&gt; 1); senão {@code custoRetidoAnterior}
     *         (se disponível e positivo); senão {@code custoPresenteAtual} mesmo (sem outra opção)
     */
    public BigDecimal aplicarFallbackRetido(BigDecimal custoPresenteAtual, BigDecimal custoRetidoAnterior) {
        boolean custoInvalido = custoPresenteAtual == null || custoPresenteAtual.compareTo(BigDecimal.ONE) <= 0;
        boolean retidoDisponivel = custoRetidoAnterior != null && custoRetidoAnterior.compareTo(BigDecimal.ZERO) > 0;
        if (custoInvalido && retidoDisponivel) {
            return custoRetidoAnterior;
        }
        return custoPresenteAtual;
    }

    private BigDecimal custoBase(BigDecimal valorUnitario, BigDecimal percentualDesconto, BigDecimal frete) {
        BigDecimal fatorDesconto = BigDecimal.ONE.subtract(
                percentualDesconto.divide(new BigDecimal("100"), ESCALA, RoundingMode.HALF_UP));
        return valorUnitario.multiply(fatorDesconto).add(frete);
    }
}
