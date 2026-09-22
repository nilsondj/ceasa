package br.com.fastshop.gan.estoque.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Service;

/**
 * Custo médio ponderado móvel — equivalente conceitual a {@code MedMovel()} no legado.
 * Ver docs-claude/business-rules/03c-custo-medio-reserva-inventario.md.
 *
 * <p>Diferente do legado — onde {@code cor_media.prg}/{@code cor_media2016.prg} estavam
 * desabilitadas e a única ferramenta ativa (`rot_medmovel.prg`) só sobrescrevia valores via
 * importação manual de CSV, sem recálculo automático — esta reescrita recalcula o custo médio
 * automaticamente a cada entrada, de forma determinística e testável.
 */
@Service
public class CustoMedioService {

    private static final int ESCALA = 4;

    /**
     * @param custoMedioAtual custo médio antes da nova entrada (pode ser zero se não havia saldo)
     * @param quantidadeAtual saldo antes da nova entrada (pode ser zero)
     * @param custoUnitarioEntrada custo unitário da mercadoria que está entrando
     * @param quantidadeEntrada quantidade que está entrando (sempre positiva)
     */
    public BigDecimal calcularNovoCustoMedio(BigDecimal custoMedioAtual, BigDecimal quantidadeAtual,
                                              BigDecimal custoUnitarioEntrada, BigDecimal quantidadeEntrada) {
        BigDecimal quantidadeTotal = quantidadeAtual.add(quantidadeEntrada);
        if (quantidadeTotal.compareTo(BigDecimal.ZERO) <= 0) {
            return custoUnitarioEntrada.setScale(ESCALA, RoundingMode.HALF_UP);
        }
        BigDecimal valorAtual = custoMedioAtual.multiply(quantidadeAtual);
        BigDecimal valorEntrada = custoUnitarioEntrada.multiply(quantidadeEntrada);
        return valorAtual.add(valorEntrada).divide(quantidadeTotal, ESCALA, RoundingMode.HALF_UP);
    }
}
