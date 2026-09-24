package br.com.fastshop.gan.parametros.precotabela.service;

import br.com.fastshop.gan.comissoes.domain.ContextoComissaoServico;
import br.com.fastshop.gan.comissoes.domain.ResultadoComissaoServico;
import br.com.fastshop.gan.comissoes.service.ComisProdService;
import br.com.fastshop.gan.comissoes.service.ReguaService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Comissão do vendedor usada por {@code rtabelaE(...)} (`ganlib6.prg:10121-10171,10254-10269`) ao
 * recalcular {@code FTABPR}. Ver docs-claude/business-rules/08b-tabela-preco-celular.md, seção "O
 * motor central de recálculo: rtabelaE", item 2.
 *
 * <p><b>Correção estrutural em relação ao legado</b>: a mesma cascata de regras hardcoded está
 * duplicada em pelo menos 3 funções do legado (`rtabelaE`, `ProcessaRajadaGravarPreco`,
 * `fGravaPreco` — achado 🔴 da Fase 2, item 5 da seção de validação) — esta reescrita consolida
 * todas em um único serviço, usado por {@code RecalculoPrecoService} (equivalente a {@code
 * rtabelaE}) e por qualquer futura extensão que precise da mesma regra (ex. um eventual {@code
 * GravacaoPrecoManualService}, fora desta versão).
 *
 * <p><b>Decisão de design</b>: as categorias de garantia/seguro/quebra e "suporte digital" delegam
 * a {@link ComisProdService} (já corrigida numa sessão anterior para não usar valores hardcoded
 * sem régua) — mas a categoria NIO/instalação/entrega programada usa aqui uma regra fixa
 * (5%, ou 0% se o código contém "COMBAT") **própria de {@code rtabelaE}**, distinta da regra de
 * {@code ComisProdService} para as mesmas réguas ({@code _nio}/{@code _INSTALACAO}, que usam um
 * percentual configurável via régua) — as duas fontes legadas realmente divergem no valor usado
 * para esta categoria, não é uma simplificação desta reescrita; replicado literalmente, sem
 * unificar. Confirmar com o time de precificação se essa divergência é intencional.
 *
 * <p><b>Decisão de design (bucket "M1")</b>: `rtabelaE` inclui um bucket de 2% para "linha M1" na
 * comissão por linha de produto, que a leitura da Fase 2 sobre `revetb.prg`
 * (docs-claude/business-rules/06c-custo-reposicao-preco.md) — uma cópia semelhante, mas não
 * confirmada idêntica, da mesma cascata noutro arquivo — não menciona. Este serviço implementa
 * exatamente o que a Fase 2 documentou para `rtabelaE`; a divergência entre os dois arquivos-fonte
 * não foi harmonizada aqui (ver README).
 */
@Service
public class RegraComissaoTabelaPrecoService {

    private static final String LINHA_AUTOMACAO = "AR";
    private static final String LINHA_M1 = "M1";
    private static final Set<String> LINHAS_1_75 = Set.of("EL", "UT", "PR");
    private static final Set<String> TABELAS_0_5_SEMPRE = Set.of("68", "71", "72", "73", "LC", "PS");
    private static final Set<String> TABELAS_0_5_SE_FILIAL_71 = Set.of("58", "92", "FI");
    private static final Set<String> TABELAS_0_5_FIXO = Set.of("74", "AE");
    private static final String PREFIXO_S800 = "S800";
    private static final String MARCADOR_SEM_COMISSAO = "COMBAT";
    private static final String FILIAL_71 = "71";

    private final ReguaService regua;
    private final ComisProdService comisProdService;
    private final BigDecimal percentualNioInstalacao;

    public RegraComissaoTabelaPrecoService(
            ReguaService regua,
            ComisProdService comisProdService,
            @Value("${gan.parametros.preco-tabela.comissao.nio-instalacao:5}") BigDecimal percentualNioInstalacao) {
        this.regua = regua;
        this.comisProdService = comisProdService;
        this.percentualNioInstalacao = percentualNioInstalacao;
    }

    /**
     * @param codigoProduto código do produto ({@code BCOD})
     * @param bnum          tabela comercial do item ({@code BNUM})
     * @param bfilial       sub-tabela/filial do item ({@code BFILIAL})
     * @param linhaProduto  linha de produto do cadastro ({@code MAT->MLINHA})
     * @param valorBase     valor sobre o qual a comissão percentual incide, quando aplicável
     * @param dataReferencia data usada pela cascata de {@code ComisProdService} (réguas com vigência)
     * @return percentual de comissão (0-100), nunca {@code null}
     */
    public BigDecimal calcular(String codigoProduto, String bnum, String bfilial, String linhaProduto,
                                BigDecimal valorBase, LocalDate dataReferencia) {
        if (regua.prefixoNaRegua("_garantia", codigoProduto)
                || regua.prefixoNaRegua("_seguro", codigoProduto)
                || regua.prefixoNaRegua("_seg_quebra", codigoProduto)) {
            return percentualEfetivo(comisProdService.calcular(contexto(codigoProduto, bnum, valorBase, dataReferencia)), valorBase);
        }
        if (regua.prefixoNaRegua("_nio", codigoProduto) || regua.prefixoNaRegua("_instalacao", codigoProduto)
                || regua.prefixoNaRegua("_entregaprg", codigoProduto)) {
            boolean semComissao = codigoProduto != null && codigoProduto.contains(MARCADOR_SEM_COMISSAO);
            return semComissao ? BigDecimal.ZERO : percentualNioInstalacao;
        }
        if (regua.prefixoNaRegua("_SUPORTEDIG", codigoProduto)) {
            return percentualEfetivo(comisProdService.calcular(contexto(codigoProduto, bnum, valorBase, dataReferencia)), valorBase);
        }
        return calcularParaProdutoFisico(bnum, bfilial, linhaProduto, codigoProduto);
    }

    private BigDecimal calcularParaProdutoFisico(String bnum, String bfilial, String linhaProduto, String codigoProduto) {
        if (LINHA_AUTOMACAO.equals(linhaProduto)) {
            return new BigDecimal("1.5");
        }
        if (TABELAS_0_5_SEMPRE.contains(bnum)) {
            return new BigDecimal("0.5");
        }
        if (TABELAS_0_5_SE_FILIAL_71.contains(bnum)) {
            return FILIAL_71.equals(bfilial) ? new BigDecimal("0.5") : BigDecimal.ZERO;
        }
        if (TABELAS_0_5_FIXO.contains(bnum)) {
            return new BigDecimal("0.5");
        }
        if (codigoProduto != null && codigoProduto.startsWith(PREFIXO_S800)) {
            return new BigDecimal("3");
        }
        if (LINHAS_1_75.contains(linhaProduto)) {
            return new BigDecimal("1.75");
        }
        if (LINHA_M1.equals(linhaProduto)) {
            return new BigDecimal("2");
        }
        return BigDecimal.ONE;
    }

    /**
     * {@link ComisProdService} pode retornar uma regra de valor fixo ({@code percentual() == null}
     * — ex. garantia abaixo do limiar de R$100). Como {@code BCOMISV} é um campo percentual, deriva
     * o percentual equivalente a partir do valor calculado quando a regra não é percentual pura.
     */
    private BigDecimal percentualEfetivo(ResultadoComissaoServico resultado, BigDecimal valorBase) {
        if (resultado.percentual() != null) {
            return resultado.percentual();
        }
        if (valorBase == null || valorBase.signum() <= 0) {
            return BigDecimal.ZERO;
        }
        return resultado.valorComissao().multiply(new BigDecimal("100"))
                .divide(valorBase, 4, RoundingMode.HALF_UP);
    }

    private ContextoComissaoServico contexto(String codigoProduto, String bnum, BigDecimal valorBase, LocalDate dataReferencia) {
        return new ContextoComissaoServico(codigoProduto, valorBase, dataReferencia, bnum, false, null,
                false, null, false, null);
    }
}
