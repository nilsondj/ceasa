package br.com.fastshop.gan.fiscalentrada.service;

import java.math.BigDecimal;
import org.springframework.stereotype.Service;

/**
 * Passo 3 do algoritmo de "quanto repor" — a quantidade líquida a pedir e a decisão de gerar
 * pedido, equivalente a {@code edifat.prg:1080-1230}. Ver
 * docs-claude/business-rules/09c-edi-reposicao-automatica.md, seção "O algoritmo completo de
 * cálculo de 'quanto repor'", Passo 3.
 */
@Service
public class CoberturaReposicaoService {

    private static final BigDecimal UM = BigDecimal.ONE;

    /** {@code nCobertura := MAX(GQTDPEDEDI, GEST_MIN)} — o maior dos dois, não um OU exclusivo. */
    public BigDecimal calcularCobertura(BigDecimal quantidadeSugerida, BigDecimal estoqueMinimo) {
        return quantidadeSugerida.max(estoqueMinimo);
    }

    /**
     * {@code nCalc := nCobertura - (eqte_atu + eqtd_nfts - bloq2 - elocp - edanif - elocq - elocb
     * - edemo)} — o chamador já resolve o estoque líquido disponível (físico + trânsito -
     * bloqueios - locado/danificado - demonstração) num único valor.
     */
    public BigDecimal calcularQuantidadeLiquida(BigDecimal cobertura, BigDecimal estoqueLiquidoDisponivel) {
        return cobertura.subtract(estoqueLiquidoDisponivel);
    }

    /** {@code qtd_final := nCalc - nAReceber} (pedidos de compra pendentes de recebimento). */
    public BigDecimal calcularQuantidadeFinal(BigDecimal quantidadeLiquida, BigDecimal quantidadeJaPendenteRecebimento) {
        return quantidadeLiquida.subtract(quantidadeJaPendenteRecebimento);
    }

    /** {@code se qtd_final >= 1} — gera/atualiza pendência EDIFAT e, na sequência, o pedido de compra. */
    public boolean deveGerarPedido(BigDecimal quantidadeFinal) {
        return quantidadeFinal.compareTo(UM) >= 0;
    }
}
