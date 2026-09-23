package br.com.fastshop.gan.comissoes.service;

import br.com.fastshop.gan.comissoes.domain.ContextoComissaoServico;
import br.com.fastshop.gan.comissoes.domain.ResultadoComissaoServico;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Cascata de decisão de comissão de <b>serviços</b> (não produtos físicos) — equivalente a
 * {@code ComisProd()} (`ganlib2.prg:56133-56278`), usada em telas de PDV/pedido para determinar o
 * percentual/valor de comissão no momento da venda. É um {@code Do Case}: a primeira condição
 * verdadeira decide o resultado, as demais não são avaliadas — esta implementação preserva
 * exatamente a mesma ordem. Ver docs-claude/business-rules/05b-comissao-regua-extrato.md, seção
 * "Tabela de comissão de serviço por tipo (ComisProd)".
 *
 * <p><b>Fora do escopo desta primeira versão</b> (ver README):
 * <ul>
 *   <li>Regra 1 (vendedor M1) e regra 4 (Comissão Mista) exigem que quem chama já tenha resolvido
 *       o percentual externamente ({@link ContextoComissaoServico#percentualM1()} /
 *       {@link ContextoComissaoServico#percentualComissaoMista()}) — os motores completos
 *       ({@code M1_CalcPercComis}/tabelas {@code M1_COMISSAO_ATENDENTES}, e a elegibilidade de
 *       Comissão Mista por cargo/lotação) não foram portados.</li>
 *   <li>O recálculo de base individualizada dentro de um conjunto/kit
 *       ({@code VerBaseComissaoCJ()}) também não é recalculado aqui — quem chama resolve e passa
 *       em {@link ContextoComissaoServico#baseCalculoConjunto()}.</li>
 * </ul>
 *
 * <p><b>Correção deliberada</b>: seis das doze regras do legado usam valores fixos hardcoded
 * (1,5%, R$6/6%, R$3/3%, R$5, R$8) sem régua associada — aqui todos viraram parâmetros
 * configuráveis ({@code gan.comissoes.comis-prod.*}), nunca literais no código-fonte.
 */
@Service
public class ComisProdService {

    private static final String PREFIXO_GIAR = "GIAR";
    private static final String PREFIXO_POSA = "GK";

    private final ReguaService regua;
    private final BigDecimal percentualSrvAutomacao;
    private final BigDecimal garantiaValorMinimo;
    private final BigDecimal garantiaPercentual;
    private final BigDecimal garantiaLimiteValor;
    private final LocalDate dataCorteNovaSeguradora;
    private final BigDecimal seguroValorMinimoLegado;
    private final BigDecimal seguroPercentualLegado;
    private final BigDecimal comboValorFixo;
    private final BigDecimal defaultValorFixo;

    public ComisProdService(
            ReguaService regua,
            @Value("${gan.comissoes.comis-prod.srv-automacao.percentual:1.5}") BigDecimal percentualSrvAutomacao,
            @Value("${gan.comissoes.comis-prod.garantia.valor-minimo:6}") BigDecimal garantiaValorMinimo,
            @Value("${gan.comissoes.comis-prod.garantia.percentual:6}") BigDecimal garantiaPercentual,
            @Value("${gan.comissoes.comis-prod.garantia.limite-valor:100}") BigDecimal garantiaLimiteValor,
            @Value("${gan.comissoes.comis-prod.seguro.data-corte-nova-seguradora:2010-01-01}")
            LocalDate dataCorteNovaSeguradora,
            @Value("${gan.comissoes.comis-prod.seguro.valor-minimo-legado:3}") BigDecimal seguroValorMinimoLegado,
            @Value("${gan.comissoes.comis-prod.seguro.percentual-legado:3}") BigDecimal seguroPercentualLegado,
            @Value("${gan.comissoes.comis-prod.combo.valor-fixo:5}") BigDecimal comboValorFixo,
            @Value("${gan.comissoes.comis-prod.default.valor-fixo:8}") BigDecimal defaultValorFixo) {
        this.regua = regua;
        this.percentualSrvAutomacao = percentualSrvAutomacao;
        this.garantiaValorMinimo = garantiaValorMinimo;
        this.garantiaPercentual = garantiaPercentual;
        this.garantiaLimiteValor = garantiaLimiteValor;
        this.dataCorteNovaSeguradora = dataCorteNovaSeguradora;
        this.seguroValorMinimoLegado = seguroValorMinimoLegado;
        this.seguroPercentualLegado = seguroPercentualLegado;
        this.comboValorFixo = comboValorFixo;
        this.defaultValorFixo = defaultValorFixo;
    }

    public ResultadoComissaoServico calcular(ContextoComissaoServico ctx) {
        String codigo = ctx.codigoProduto();

        if (ctx.vendedorM1()) {
            return percentual("M1", ctx.percentualM1(), ctx.valor());
        }
        if (regua.prefixoNaRegua("_srv_automacao", codigo)) {
            return percentual("SRV_AUTOMACAO", percentualSrvAutomacao, ctx.valor());
        }
        if (codigo != null && codigo.startsWith(PREFIXO_GIAR)) {
            BigDecimal base = baseComissao(ctx);
            return percentual("GIAR", regua.valorNumericoUnico("_COMISGIAR"), base);
        }
        if (ctx.vendedorComissaoMista()) {
            return percentual("COMISSAO_MISTA", ctx.percentualComissaoMista(), ctx.valor());
        }
        if (regua.prefixoNaRegua("_INSTALACAO", codigo)) {
            BigDecimal base = baseComissao(ctx);
            return percentual("INSTALACAO", regua.valorNumericoUnico("_COMISINT"), base);
        }
        if (regua.prefixoNaRegua("_garantia", codigo)) {
            return valorMinimoOuPercentual("GARANTIA", ctx.valor(), garantiaLimiteValor, garantiaValorMinimo, garantiaPercentual);
        }
        if (regua.prefixoNaRegua("_seguro", codigo)
                || regua.prefixoNaRegua("_seg_quebra", codigo)
                || regua.prefixoNaRegua("_QUEBRA_ACIDENTAL", codigo)) {
            return calcularSeguro(ctx);
        }
        if (regua.prefixoNaRegua("_combo", codigo)) {
            return fixo("COMBO", comboValorFixo);
        }
        if (regua.prefixoNaRegua("_nio", codigo)) {
            return percentual("NIO", regua.valorNumericoUnico("_comis_nio"), ctx.valor());
        }
        if (regua.prefixoNaRegua("_SUPORTEDIG", codigo)) {
            return percentual("SUPORTE_DIGITAL", regua.valorNumericoUnico("_comis_SupDig"), ctx.valor());
        }
        if (codigo != null && codigo.startsWith(PREFIXO_POSA)) {
            return percentual("POSA", regua.valorNumericoUnico("_comis_posa"), ctx.valor());
        }
        return fixo("DEFAULT", defaultValorFixo);
    }

    /**
     * Regra 7 (seguro): antes da "Nova Seguradora", sempre R$3/3% (limiar de R$100). Depois, se a
     * tabela está na exceção {@code _TAB_EXC_COMIS_SEG}, mantém R$3/3%; senão usa o valor mínimo
     * ({@code _VL_MIN_COMIS_SEG}) e o percentual ({@code _PORC_COMIS_SEG}) parametrizados.
     */
    private ResultadoComissaoServico calcularSeguro(ContextoComissaoServico ctx) {
        boolean antesDaNovaSeguradora = ctx.dataVenda() == null || ctx.dataVenda().isBefore(dataCorteNovaSeguradora);
        boolean tabelaExcecao = regua.contemValor("_TAB_EXC_COMIS_SEG", ctx.tabela());
        if (antesDaNovaSeguradora || tabelaExcecao) {
            return valorMinimoOuPercentual("SEGURO_LEGADO", ctx.valor(), new BigDecimal("100"),
                    seguroValorMinimoLegado, seguroPercentualLegado);
        }
        BigDecimal valorMinimoConfigurado = regua.valorNumericoUnico("_VL_MIN_COMIS_SEG");
        BigDecimal percentualConfigurado = regua.valorNumericoUnico("_PORC_COMIS_SEG");
        BigDecimal valorCalculado = aplicarPercentual(ctx.valor(), percentualConfigurado);
        BigDecimal valorFinal = valorCalculado.max(valorMinimoConfigurado);
        return new ResultadoComissaoServico("SEGURO_NOVA_SEGURADORA", percentualConfigurado, valorFinal);
    }

    /** Regras 6 e 7 (ramo legado): valor mínimo fixo quando {@code valor < limite}, senão percentual fixo. */
    private ResultadoComissaoServico valorMinimoOuPercentual(String nomeRegra, BigDecimal valor, BigDecimal limite,
                                                               BigDecimal valorMinimo, BigDecimal percentual) {
        if (valor.compareTo(limite) < 0) {
            return new ResultadoComissaoServico(nomeRegra, null, valorMinimo);
        }
        return percentual(nomeRegra, percentual, valor);
    }

    private BigDecimal baseComissao(ContextoComissaoServico ctx) {
        return ctx.conjunto() && ctx.baseCalculoConjunto() != null ? ctx.baseCalculoConjunto() : ctx.valor();
    }

    private ResultadoComissaoServico percentual(String nomeRegra, BigDecimal percentual, BigDecimal base) {
        return new ResultadoComissaoServico(nomeRegra, percentual, aplicarPercentual(base, percentual));
    }

    private ResultadoComissaoServico fixo(String nomeRegra, BigDecimal valorFixo) {
        return new ResultadoComissaoServico(nomeRegra, null, valorFixo);
    }

    private BigDecimal aplicarPercentual(BigDecimal base, BigDecimal percentual) {
        return base.multiply(percentual).divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);
    }
}
