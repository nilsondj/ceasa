package br.com.fastshop.gan.parametros.service;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.parametros.domain.ItemFreteRateado;
import br.com.fastshop.gan.parametros.domain.ItemRateioFrete;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Rateia o valor total de uma fatura de frete entre as notas fiscais que a compõem,
 * proporcionalmente à cubagem — equivalente a {@code frateioFrete()} (`ganlib4.prg:9764-9866`,
 * atalho `[ALT+R]`). Ver docs-claude/business-rules/08c-frete-agendamento-entrega.md, seção 2.5.
 *
 * <p>A última nota da lista absorve o resíduo de arredondamento acumulado, recebendo {@code
 * valorTotalFatura - soma dos demais rateios já aplicados} em vez do valor proporcional — mesma
 * técnica do legado para eliminar a diferença de centavos residual do rateio proporcional.
 *
 * <p>{@code roadshow_calc()} (cálculo de cubagem) não é portado — a cubagem de cada nota é
 * fornecida por quem chama.
 */
@Service
public class RateioFreteService {

    public List<ItemFreteRateado> ratear(BigDecimal valorTotalFatura, List<ItemRateioFrete> itens,
                                          boolean tituloJaGerado) {
        if (tituloJaGerado) {
            throw new RegraNegocioException("FATURA LIBERADA SOMENTE PARA CONSULTA");
        }
        if (itens.isEmpty()) {
            return List.of();
        }
        BigDecimal cubagemTotal = itens.stream().map(ItemRateioFrete::cubagem).reduce(BigDecimal.ZERO, BigDecimal::add);

        List<ItemFreteRateado> resultado = new ArrayList<>();
        BigDecimal somaJaRateada = BigDecimal.ZERO;
        for (int i = 0; i < itens.size() - 1; i++) {
            ItemRateioFrete item = itens.get(i);
            BigDecimal valorRateado = valorTotalFatura.multiply(item.cubagem())
                    .divide(cubagemTotal, 2, RoundingMode.HALF_UP);
            resultado.add(new ItemFreteRateado(item.chaveNotaFiscal(), valorRateado));
            somaJaRateada = somaJaRateada.add(valorRateado);
        }

        ItemRateioFrete ultimo = itens.get(itens.size() - 1);
        resultado.add(new ItemFreteRateado(ultimo.chaveNotaFiscal(), valorTotalFatura.subtract(somaJaRateada)));
        return resultado;
    }
}
