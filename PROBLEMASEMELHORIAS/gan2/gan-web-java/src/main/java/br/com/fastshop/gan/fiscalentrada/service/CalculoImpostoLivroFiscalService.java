package br.com.fastshop.gan.fiscalentrada.service;

import br.com.fastshop.gan.fiscalsaida.service.ArredondamentoFiscalService;
import java.math.BigDecimal;
import org.springframework.stereotype.Service;

/**
 * Cálculo de impostos dentro de {@code Reg_NF_Ent_LF} (só livro fiscal, `EREMAT_CP`) —
 * equivalente a `ganlib1.prg:2355-2356,2376,2384`. Diferente de `ERECOMP`, não há função de
 * cálculo compartilhada: os valores são calculados inline e gravados diretamente nos campos de
 * `EREMAT_CP`. Reaproveita {@link ArredondamentoFiscalService#truncar} para `myround()`, mesma
 * distinção truncamento-não-arredondamento já estabelecida no módulo Fiscal Saída. Ver
 * docs-claude/business-rules/09a-notas-fiscais-entrada.md, seção 4.1.
 */
@Service
public class CalculoImpostoLivroFiscalService {

    private final ArredondamentoFiscalService arredondamentoFiscalService;

    public CalculoImpostoLivroFiscalService(ArredondamentoFiscalService arredondamentoFiscalService) {
        this.arredondamentoFiscalService = arredondamentoFiscalService;
    }

    /** {@code eremat_cp->evl_ipi := (nBase_ipi * (nAliq_IPI/100))}. */
    public BigDecimal calcularValorIpi(BigDecimal baseIpi, BigDecimal aliquotaIpi) {
        return baseIpi.multiply(aliquotaIpi).divide(new BigDecimal("100"));
    }

    /** {@code eremat_cp->evl_icms := (nBase_icm * (nAliq_ICMS/100))}. */
    public BigDecimal calcularValorIcms(BigDecimal baseIcms, BigDecimal aliquotaIcms) {
        return baseIcms.multiply(aliquotaIcms).divide(new BigDecimal("100"));
    }

    /** {@code nValorIPI := myround((EQTE*EVL_UNIT) * EALIQ_IPI/100, 2)}. */
    public BigDecimal calcularValorIpiPorItem(BigDecimal quantidade, BigDecimal valorUnitario, BigDecimal aliquotaIpi) {
        BigDecimal valorBruto = quantidade.multiply(valorUnitario).multiply(aliquotaIpi)
                .divide(new BigDecimal("100"));
        return arredondamentoFiscalService.truncar(valorBruto, 2);
    }

    /** {@code nBaseCOFINS := myround((EQTE*EVL_UNIT) + nValorIPI + EVL_FRETE, 2)}. */
    public BigDecimal calcularBasePisCofins(BigDecimal quantidade, BigDecimal valorUnitario,
                                             BigDecimal valorIpi, BigDecimal valorFrete) {
        BigDecimal baseBruta = quantidade.multiply(valorUnitario).add(valorIpi).add(valorFrete);
        return arredondamentoFiscalService.truncar(baseBruta, 2);
    }
}
