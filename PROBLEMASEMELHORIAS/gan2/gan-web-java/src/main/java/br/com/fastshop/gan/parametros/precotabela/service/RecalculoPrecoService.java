package br.com.fastshop.gan.parametros.precotabela.service;

import br.com.fastshop.gan.parametros.precotabela.domain.ContextoRecalculoPreco;
import br.com.fastshop.gan.parametros.precotabela.domain.ResultadoRecalculoPreco;
import br.com.fastshop.gan.parametros.precotabela.domain.TabelaPrecoItem;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Set;
import org.springframework.stereotype.Service;

/**
 * Motor central de recálculo de {@code FTABPR} — equivalente a {@code rtabelaE(nProc, ppll,
 * lAlteraReg, nCustoR, lPAF, lFromRevTbe)} (`ganlib6.prg:10073-10381`). Ver
 * docs-claude/business-rules/08b-tabela-preco-celular.md, seção "O motor central de recálculo:
 * rtabelaE".
 *
 * <p><b>Correção estrutural em relação ao legado</b>: a aprovação automática ({@link
 * #recalcular}, item de aprovação) nunca usa lista hardcoded de nomes de ex-funcionários
 * (`"MARIE_JULIO_MILTON_MARIO"`/`"MARIE_JULIO_"`, achado 🔴 da Fase 2, item 6 da seção de
 * validação) — quando a margem não atinge o piso, a pendência fica associada ao login recebido em
 * {@link ContextoRecalculoPreco#aprovadorLogado()}, resolvido por autorização de papel/permissão
 * de quem chama, nunca por nome literal no código.
 *
 * <p><b>Decisão de design (fórmula de markup)</b>: a Fase 2 não documentou a fórmula exata de
 * {@code rtabelaE} para markups/limites (item 6, descrito apenas como "fórmulas encadeadas"), mas
 * documentou a fórmula concreta do mesmo cálculo em `revetb.prg`
 * (docs-claude/business-rules/06c-custo-reposicao-preco.md: {@code pp = comissões+ganho+bljp+blja+
 * badm+confins+pis+icms+adicional; ppz1 = int((custo/(1-((pp+juros)/100)))+.5)}). Como as duas
 * rotinas operam sobre o mesmo campo (`FTABPR`) com a mesma forma de cálculo, esta reescrita usa a
 * fórmula confirmada de `revetb.prg` para `rtabelaE`, sem harmonizar/inventar uma fórmula própria
 * — confirmar com o time de precificação se as duas rotinas realmente convergem para a mesma
 * fórmula antes de tratar isso como definitivo.
 *
 * <p><b>Decisão de design (BPRECO2)</b>: {@code BPRECO2 = INT(BPRECO1*.88/.88+.5)} é
 * matematicamente uma identidade (acha da Fase 2, ponto de validação #3) — replicado literalmente,
 * não "corrigido" para o coeficiente `.82/.88` usado em `fGravaPreco`, já que a Fase 2 não confirma
 * qual dos dois é o comportamento correto.
 *
 * <p><b>Fora desta versão</b> (ver README): o piso/teto real de PIS/COFINS dependeria de tabela
 * fiscal externa (aqui recebidos já resolvidos via {@link ContextoRecalculoPreco}); a replicação
 * para a tabela auxiliar de PAF-ECF (item 11, {@code AtualizaTabPrOra()}); o caso especial de
 * conjunto com rateio desativado em {@code GravaNovoPrecoEtiqueta()} (usa apenas o caminho
 * "default", preço de etiqueta = {@code INT(BPRCAL+.99)}).
 */
@Service
public class RecalculoPrecoService {

    private static final BigDecimal CEM = new BigDecimal("100");
    private static final BigDecimal TRES = new BigDecimal("3");
    private static final BigDecimal UM_REAL = BigDecimal.ONE;
    private static final Set<String> FILIAIS_PISO = Set.of("75", "76");

    public ResultadoRecalculoPreco recalcular(TabelaPrecoItem item, ContextoRecalculoPreco ctx) {
        item.setComissaoVendedor(ctx.comissaoVendedor());
        item.setAliquotaIcms(ctx.aliquotaIcms());

        BigDecimal somaComponentes = somaComponentes(ctx);
        BigDecimal precoComJuros = dividirPorMargemComplementar(ctx.custoReposicao(),
                somaComponentes.add(nvl(ctx.taxaJurosPeriodo())));
        BigDecimal precoCalculado = arredondarMeio(precoComJuros);

        item.setMarkupGanho(ctx.percentualGanho());
        item.setPrecoCalculado(precoCalculado);

        if (ctx.taxaPromocional() != null && ctx.taxaPromocional().signum() > 0) {
            item.setPrecoPromocional(divisao(nvl(item.getValorJurosPromocao()), ctx.taxaPromocional()));
        }

        recalcularPrecoEtiqueta(item, ctx, precoCalculado);
        atualizarMargemReal(item, ctx.custoReposicao());
        aprovarAutomaticamente(item, ctx, somaComponentes);
        aplicarPisoFiliais75e76(item, ctx);

        if (item.getPrecoEtiqueta() != null && item.getPrecoEtiqueta().signum() < 0) {
            return ResultadoRecalculoPreco.criarParaExcluir(
                    "BPRECO1 negativo apos recalculo (REVETB(4)/rtabelaE item 10)");
        }
        return ResultadoRecalculoPreco.criarValido();
    }

    private BigDecimal somaComponentes(ContextoRecalculoPreco ctx) {
        return nvl(ctx.comissaoVendedor())
                .add(nvl(ctx.percentualGanho()))
                .add(nvl(ctx.percentualBljp()))
                .add(nvl(ctx.percentualBlja()))
                .add(nvl(ctx.percentualBadm()))
                .add(nvl(ctx.percentualPis()))
                .add(nvl(ctx.percentualCofins()))
                .add(nvl(ctx.aliquotaIcms()))
                .add(nvl(ctx.percentualAdicional()));
    }

    private BigDecimal dividirPorMargemComplementar(BigDecimal custo, BigDecimal margemPercentual) {
        BigDecimal complementar = BigDecimal.ONE.subtract(margemPercentual.divide(CEM, 6, RoundingMode.HALF_UP));
        return custo.divide(complementar, 6, RoundingMode.HALF_UP);
    }

    /** Item 7 — {@code BPRECO1} só é recalculado sob as condições de {@code nProc}, preservando preço manual. */
    private void recalcularPrecoEtiqueta(TabelaPrecoItem item, ContextoRecalculoPreco ctx, BigDecimal precoCalculado) {
        BigDecimal precoAtual = nvl(item.getPrecoEtiqueta());
        boolean recalcula;
        if (ctx.nProc() == 2) {
            recalcula = precoAtual.compareTo(precoCalculado) < 0 && !ctx.tabelaDeLoja();
        } else if (ctx.nProc() == 3) {
            BigDecimal diferenca = precoCalculado.subtract(precoAtual).abs();
            recalcula = diferenca.compareTo(UM_REAL) > 0 || ctx.lote() || precoAtual.signum() == 0;
        } else {
            recalcula = false;
        }
        if (recalcula) {
            item.setPrecoEtiqueta(precoCalculado.add(new BigDecimal("0.99")).setScale(0, RoundingMode.FLOOR));
        }
        BigDecimal precoEtiqueta = nvl(item.getPrecoEtiqueta());
        item.setPrecoParcela2(arredondarMeio(precoEtiqueta.multiply(new BigDecimal("0.88"))
                .divide(new BigDecimal("0.88"), 6, RoundingMode.HALF_UP)));
        item.setPrecoParcela3(arredondarMeio(precoEtiqueta.multiply(new BigDecimal("0.88"))
                .divide(new BigDecimal("0.93"), 6, RoundingMode.HALF_UP)));
    }

    /**
     * {@code BMARG} — margem realmente embutida no preço de etiqueta final (após arredondamento
     * para cima em {@link #recalcularPrecoEtiqueta}), não a soma teórica de componentes: é essa
     * folga do arredondamento que forma o "colchão" comparado no item 8.
     */
    private void atualizarMargemReal(TabelaPrecoItem item, BigDecimal custoReposicao) {
        BigDecimal precoEtiqueta = nvl(item.getPrecoEtiqueta());
        if (precoEtiqueta.signum() <= 0) {
            item.setMargem(new BigDecimal("-100"));
            return;
        }
        BigDecimal margem = BigDecimal.ONE.subtract(custoReposicao.divide(precoEtiqueta, 6, RoundingMode.HALF_UP))
                .multiply(CEM);
        item.setMargem(margem);
    }

    /** Item 8 — aprovação automática quando a margem real cobre impostos+comissões+ganho+3 p.p. de colchão. */
    private void aprovarAutomaticamente(TabelaPrecoItem item, ContextoRecalculoPreco ctx, BigDecimal somaComponentes) {
        if (item.isServico()) {
            item.setAprovacao("ok");
            return;
        }
        BigDecimal limiar = somaComponentes.add(TRES);
        BigDecimal margemEfetiva = nvl(item.getMargem());
        if (margemEfetiva.compareTo(limiar) >= 0) {
            item.setAprovacao("AUTOMATICO");
        } else if (ctx.nProc() == 1) {
            item.setAprovacao(ctx.aprovadorLogado());
        }
    }

    /** Item 9 — piso de preço nas filiais 75/76: nunca abaixo do custo ajustado por juros. */
    private void aplicarPisoFiliais75e76(TabelaPrecoItem item, ContextoRecalculoPreco ctx) {
        if (!FILIAIS_PISO.contains(item.getBfilial()) || item.getPrecoEtiqueta() == null) {
            return;
        }
        BigDecimal fatorJuros = BigDecimal.ONE.add(nvl(ctx.taxaJurosPeriodo()).divide(CEM, 6, RoundingMode.HALF_UP));
        BigDecimal piso = ctx.custoReposicao().multiply(fatorJuros).add(new BigDecimal("0.99"))
                .setScale(0, RoundingMode.FLOOR);
        if (item.getPrecoEtiqueta().compareTo(piso) < 0) {
            item.setPrecoEtiqueta(piso);
            item.setLimiteGerencia(piso);
            item.setLimiteVenda(piso);
            item.setLimitePreco(piso);
        }
    }

    private BigDecimal divisao(BigDecimal dividendo, BigDecimal divisor) {
        return dividendo.divide(divisor, 2, RoundingMode.HALF_UP);
    }

    private BigDecimal arredondarMeio(BigDecimal valor) {
        return valor.setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal nvl(BigDecimal valor) {
        return valor == null ? BigDecimal.ZERO : valor;
    }
}
