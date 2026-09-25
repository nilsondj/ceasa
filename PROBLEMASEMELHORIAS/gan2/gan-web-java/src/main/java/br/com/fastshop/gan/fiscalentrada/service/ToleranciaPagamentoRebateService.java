package br.com.fastshop.gan.fiscalentrada.service;

import br.com.fastshop.gan.fiscalsaida.service.ArredondamentoFiscalService;
import java.math.BigDecimal;
import org.springframework.stereotype.Service;

/**
 * Conciliação de recebimento de ficha de rebate — equivalente ao bloco de {@code cpmail.prg:266-
 * 278} ("Etapa 02/19", Revisando Rebate), com a mesma tolerância de R$ 2,00 usada também em
 * {@code reb_pre()}. Ver docs-claude/business-rules/09b-custo-reposicao-rebate.md, seções 4 e 7.
 *
 * <p><b>🔴 Achado de compliance não resolvido</b>: a Fase 2 marca a tolerância de R$ 2,00 como
 * hardcoded e não indexada à inflação — confirmar com o time financeiro antes de portar como
 * constante fixa em produção (ponto de validação humana #8 do documento de origem).
 */
@Service
public class ToleranciaPagamentoRebateService {

    private static final BigDecimal TOLERANCIA = new BigDecimal("2");

    private final ArredondamentoFiscalService arredondamentoFiscalService;

    public ToleranciaPagamentoRebateService(ArredondamentoFiscalService arredondamentoFiscalService) {
        this.arredondamentoFiscalService = arredondamentoFiscalService;
    }

    /** {@code bvrtot := round(((bqte*bunit)/(1+(bipi/100)))*(1-(bicm/100)),2)}. */
    public BigDecimal calcularValorTotalFicha(BigDecimal quantidade, BigDecimal valorUnitario,
                                               BigDecimal aliquotaIpi, BigDecimal aliquotaIcms) {
        BigDecimal cem = new BigDecimal("100");
        BigDecimal bruto = quantidade.multiply(valorUnitario)
                .divide(BigDecimal.ONE.add(aliquotaIpi.divide(cem)), 10, java.math.RoundingMode.HALF_UP)
                .multiply(BigDecimal.ONE.subtract(aliquotaIcms.divide(cem)));
        return arredondamentoFiscalService.arredondarPadrao(bruto, 2);
    }

    /** {@code bvrrec := if(abs(vx)>bvrtot, bvrtot, abs(vx))} — nunca ultrapassa o total da ficha. */
    public BigDecimal calcularValorRecebido(BigDecimal valorAbsolutoRecebidoTitulos, BigDecimal valorTotalFicha) {
        BigDecimal valorAbsoluto = valorAbsolutoRecebidoTitulos.abs();
        return valorAbsoluto.compareTo(valorTotalFicha) > 0 ? valorTotalFicha : valorAbsoluto;
    }

    /** {@code bstatus := abs(bvrtot-bvrrec)<2} — tolerância estrita (não {@code <=}). */
    public boolean pago(BigDecimal valorTotalFicha, BigDecimal valorRecebido) {
        return valorTotalFicha.subtract(valorRecebido).abs().compareTo(TOLERANCIA) < 0;
    }
}
