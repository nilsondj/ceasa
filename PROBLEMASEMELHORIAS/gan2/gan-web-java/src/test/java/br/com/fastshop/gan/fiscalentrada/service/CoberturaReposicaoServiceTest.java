package br.com.fastshop.gan.fiscalentrada.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/** Valida o Passo 3 (quantidade líquida a pedir) do algoritmo de edifat.prg:1080-1230. */
class CoberturaReposicaoServiceTest {

    private final CoberturaReposicaoService service = new CoberturaReposicaoService();

    @Test
    void coberturaEhOMaiorEntreSugeridaEEstoqueMinimo() {
        assertThat(service.calcularCobertura(new BigDecimal("50"), new BigDecimal("80")))
                .isEqualByComparingTo("80");
        assertThat(service.calcularCobertura(new BigDecimal("100"), new BigDecimal("80")))
                .isEqualByComparingTo("100");
    }

    @Test
    void quantidadeLiquidaSubtraiEstoqueDisponivel() {
        BigDecimal resultado = service.calcularQuantidadeLiquida(new BigDecimal("100"), new BigDecimal("30"));

        assertThat(resultado).isEqualByComparingTo("70");
    }

    @Test
    void quantidadeFinalSubtraiPendenteDeRecebimento() {
        BigDecimal resultado = service.calcularQuantidadeFinal(new BigDecimal("70"), new BigDecimal("20"));

        assertThat(resultado).isEqualByComparingTo("50");
    }

    @Test
    void geraPedidoSoQuandoQuantidadeFinalEhPeloMenosUm() {
        assertThat(service.deveGerarPedido(new BigDecimal("1"))).isTrue();
        assertThat(service.deveGerarPedido(new BigDecimal("0.99"))).isFalse();
        assertThat(service.deveGerarPedido(BigDecimal.ZERO)).isFalse();
        assertThat(service.deveGerarPedido(new BigDecimal("-5"))).isFalse();
    }
}
