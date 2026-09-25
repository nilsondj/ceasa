package br.com.fastshop.gan.fiscalentrada.service;

import java.math.BigDecimal;
import org.springframework.stereotype.Service;

/**
 * Equivalente a {@code dgCalcReb()}/{@code dgVbUnRe()} (`gan_23f.prg:73094-73112`), compartilhado
 * entre {@code ECREBATE} e {@code ECREBPOS}: o valor líquido do rebate é sempre o valor bruto
 * informado deflacionado pela alíquota **combinada** de PIS/COFINS, nunca calculado por alíquotas
 * separadas. Ver docs-claude/business-rules/09b-custo-reposicao-rebate.md, seção 5.2.
 */
@Service
public class CalculoRebateLiquidoService {

    private static final BigDecimal CEM = new BigDecimal("100");

    /** {@code EVRUNIT := EVBUNRE * (1 - EPISCOF/100)}. */
    public BigDecimal calcularValorLiquido(BigDecimal valorBrutoUnitario, BigDecimal aliquotaPisCofinsCombinada) {
        return valorBrutoUnitario.multiply(BigDecimal.ONE.subtract(aliquotaPisCofinsCombinada.divide(CEM)));
    }
}
