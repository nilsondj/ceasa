package br.com.fastshop.gan.parametros.service;

import br.com.fastshop.gan.parametros.domain.ItemFrete;
import br.com.fastshop.gan.parametros.domain.TabelaFrete;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Calcula o frete cobrado do cliente por item e por pedido — equivalente a {@code CalcFret()}
 * (`ganlib2.prg:8283-8462`). Ver
 * docs-claude/business-rules/08c-frete-agendamento-entrega.md, seção 1.2.
 *
 * <p><b>Deliberadamente fora desta versão</b>: agregação de itens de "conjunto" (kit), rateio
 * proporcional para pedidos de revenda, o prompt de múltiplas remessas e o "frete contábil"
 * segregado (`CalcFret_IFRS15`, exigência de IFRS 15) — ver README.
 */
@Service
public class CalcFreteService {

    public BigDecimal calcularFreteItem(ItemFrete item, TabelaFrete tabela) {
        if (item.isento()) {
            return BigDecimal.ZERO;
        }
        BigDecimal percentual = item.linhaBranca() ? tabela.getPercentualLinhaBranca() : tabela.getPercentualOutrasLinhas();
        BigDecimal minimo = item.linhaBranca() ? tabela.getMinimoLinhaBranca() : tabela.getMinimoOutrasLinhas();

        BigDecimal freteCheio;
        if (percentual.signum() > 0) {
            freteCheio = item.quantidade().multiply(item.valorUnitario())
                    .multiply(percentual).divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP);
        } else {
            freteCheio = item.quantidade().multiply(minimo);
        }
        return freteCheio.max(minimo).setScale(2, RoundingMode.HALF_UP);
    }

    public BigDecimal calcularFretePedido(List<ItemFrete> itens, TabelaFrete tabela) {
        BigDecimal total = BigDecimal.ZERO;
        for (ItemFrete item : itens) {
            total = total.add(calcularFreteItem(item, tabela));
        }
        return total;
    }

    /** Equivalente a {@code VaiCobrarFrete()} — registro com os 4 campos zerados = frete grátis explícito. */
    public boolean vaiCobrarFrete(TabelaFrete tabela) {
        return !tabela.todosCamposZerados();
    }
}
