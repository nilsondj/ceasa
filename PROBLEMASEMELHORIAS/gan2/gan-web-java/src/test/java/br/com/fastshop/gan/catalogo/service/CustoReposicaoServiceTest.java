package br.com.fastshop.gan.catalogo.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/**
 * Valida as variantes de custo de reposição — ver
 * docs-claude/business-rules/06c-custo-reposicao-preco.md, "Variantes de custo de reposição
 * em MAT".
 */
class CustoReposicaoServiceTest {

    private final CustoReposicaoService service = new CustoReposicaoService();

    @Test
    void custoPresenteComAvpDesligadoFicaNominal() {
        BigDecimal custo = service.calcularCustoPresente(
                new BigDecimal("100"), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("1.10"), false);

        assertThat(custo).isEqualByComparingTo("100.0000");
    }

    @Test
    void custoPresenteComAvpLigadoEDeflacionado() {
        BigDecimal custo = service.calcularCustoPresente(
                new BigDecimal("110"), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("1.10"), true);

        assertThat(custo).isEqualByComparingTo("100.0000");
    }

    @Test
    void custoAvpSempreDeflacionadoIndependenteDeFlag() {
        BigDecimal custo = service.calcularCustoAvp(
                new BigDecimal("110"), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("1.10"));

        assertThat(custo).isEqualByComparingTo("100.0000");
    }

    @Test
    void descontoEFreteEntramNaBaseDeCalculo() {
        // 100 * (1 - 10%) + 5 = 95
        BigDecimal custo = service.calcularCustoPresente(
                new BigDecimal("100"), new BigDecimal("10"), new BigDecimal("5"), BigDecimal.ONE, false);

        assertThat(custo).isEqualByComparingTo("95.0000");
    }

    @Test
    void custoComJurosInflaCustoPresentePeloFatorDeGiro() {
        BigDecimal custo = service.calcularCustoComJuros(new BigDecimal("100.00"), new BigDecimal("1.05"));

        assertThat(custo).isEqualByComparingTo("105.00");
    }

    @Test
    void fallbackRetidoNaoAtivaQuandoCustoPresenteEValido() {
        BigDecimal resultado = service.aplicarFallbackRetido(new BigDecimal("50"), new BigDecimal("40"));
        assertThat(resultado).isEqualByComparingTo("50");
    }

    @Test
    void fallbackRetidoAtivaQuandoCustoPresenteZeradoOuInvalido() {
        BigDecimal resultado = service.aplicarFallbackRetido(BigDecimal.ZERO, new BigDecimal("40"));
        assertThat(resultado).isEqualByComparingTo("40");

        BigDecimal resultadoNulo = service.aplicarFallbackRetido(null, new BigDecimal("40"));
        assertThat(resultadoNulo).isEqualByComparingTo("40");
    }

    @Test
    void fallbackRetidoSemValorRetidoDisponivelMantemOriginal() {
        BigDecimal resultado = service.aplicarFallbackRetido(BigDecimal.ZERO, null);
        assertThat(resultado).isEqualByComparingTo(BigDecimal.ZERO);
    }
}
