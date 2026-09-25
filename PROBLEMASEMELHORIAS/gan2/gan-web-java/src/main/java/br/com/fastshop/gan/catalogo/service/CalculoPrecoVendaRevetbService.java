package br.com.fastshop.gan.catalogo.service;

import br.com.fastshop.gan.catalogo.domain.ResultadoPrecoVendaRevetb;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Service;

/**
 * A fórmula de precificação de {@code rtabela_rev()} dentro de {@code revetb.prg:666-687} —
 * markup bruto sobre o custo de reposição, mais os preços derivados {@code BPRECO2}/
 * {@code BPRECO3}. Ver docs-claude/business-rules/06c-custo-reposicao-preco.md, seção
 * "revetb.prg", item 4.
 *
 * <p><b>Componentes de {@code pp} resolvidos pelo chamador</b>: {@code bcomisr}/{@code bcomisv}
 * (comissões — ver {@link RegraComissaoRevetbService} para {@code bcomisv}), {@code bgn}
 * (markup bruto cadastrado), {@code bljp}/{@code blja} (encargos de loja própria/alugada),
 * {@code badm} (administrativa), {@code bconfins}/{@code bpis} (PIS/COFINS), {@code redIcm}
 * (redução de ICMS — ver {@code AliquotaIcmsService}/{@code FatorReducaoBaseIcmsService} do
 * módulo Fiscal Saída, mesmas funções {@code aicm}/{@code abc_icm} citadas pela Fase 2 para este
 * ponto) e {@code badd} (acréscimo adicional) — nenhum desses é recalculado aqui, são lidos/
 * compostos pelo chamador exatamente como o legado lê os campos já cadastrados em {@code FTABPR}
 * antes de somá-los.
 *
 * <p><b>Decisão de design não resolvida</b>: a semântica exata de {@code BPRECO2}/{@code BPRECO3}
 * (fatores fixos {@code 0,82/0,88} e {@code 0,82/0,93}) não é confirmada pela Fase 2 — replicada
 * literalmente; validar com o time de precificação antes de expor esses dois campos como preço
 * "oficial" de algum canal específico.
 */
@Service
public class CalculoPrecoVendaRevetbService {

    private static final BigDecimal CEM = new BigDecimal("100");
    private static final BigDecimal FATOR_A = new BigDecimal("0.82");
    private static final BigDecimal FATOR_B_PRECO2 = new BigDecimal("0.88");
    private static final BigDecimal FATOR_B_PRECO3 = new BigDecimal("0.93");

    /**
     * @param custo               custo de reposição do item ({@code _custo})
     * @param somaPercentuaisPp   {@code pp = bcomisr+bcomisv+bgn+bljp+blja+badm+bconfins+bpis+
     *                            redIcm+badd} — soma já composta pelo chamador
     * @param taxaFinanceiraPptx  {@code pptx} — taxa financeira do prazo de pagamento
     *                            ({@code acha_dm}/{@code acha_tx})
     */
    public ResultadoPrecoVendaRevetb calcular(BigDecimal custo, BigDecimal somaPercentuaisPp,
                                               BigDecimal taxaFinanceiraPptx) {
        BigDecimal percentualTotal = somaPercentuaisPp.add(taxaFinanceiraPptx);
        BigDecimal fatorDivisor = BigDecimal.ONE.subtract(percentualTotal.divide(CEM, 10, RoundingMode.HALF_UP));
        BigDecimal preco1 = custo.divide(fatorDivisor, 0, RoundingMode.HALF_UP);

        BigDecimal preco2 = preco1.multiply(FATOR_A).divide(FATOR_B_PRECO2, 0, RoundingMode.HALF_UP);
        BigDecimal preco3 = preco1.multiply(FATOR_A).divide(FATOR_B_PRECO3, 0, RoundingMode.HALF_UP);

        BigDecimal margem = taxaFinanceiraPptx.add(somaPercentuaisPp);

        return new ResultadoPrecoVendaRevetb(preco1, preco2, preco3, taxaFinanceiraPptx, margem);
    }
}
