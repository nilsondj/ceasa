package br.com.fastshop.gan.fiscalsaida.service;

import java.math.BigDecimal;
import org.springframework.stereotype.Service;

/**
 * Calendário de transição da partilha do ICMS entre UF de origem e destino (EC 87/2015) —
 * equivalente a {@code GetPercPartilhaICMS()} (`ganlib3.prg:73431-73446`). Ver
 * docs-claude/business-rules/02b-calculo-impostos-nfe.md, seção 4.3.
 */
@Service
public class PercentualPartilhaIcmsService {

    private static final BigDecimal PERCENTUAL_ATE_2016 = new BigDecimal("40");
    private static final BigDecimal PERCENTUAL_2017 = new BigDecimal("60");
    private static final BigDecimal PERCENTUAL_2018 = new BigDecimal("80");
    private static final BigDecimal PERCENTUAL_DESDE_2019 = new BigDecimal("100");

    /** @return o percentual do DIFAL destinado à UF de destino; o restante vai para a UF remetente. */
    public BigDecimal percentualUfDestino(int ano) {
        if (ano >= 2019) {
            return PERCENTUAL_DESDE_2019;
        }
        if (ano == 2018) {
            return PERCENTUAL_2018;
        }
        if (ano == 2017) {
            return PERCENTUAL_2017;
        }
        return PERCENTUAL_ATE_2016;
    }

    /** {@code true} a partir de 2019 — 100% do DIFAL vai para a UF de destino, nada para a remetente. */
    public boolean partilhaIntegralParaDestino(int ano) {
        return ano >= 2019;
    }
}
