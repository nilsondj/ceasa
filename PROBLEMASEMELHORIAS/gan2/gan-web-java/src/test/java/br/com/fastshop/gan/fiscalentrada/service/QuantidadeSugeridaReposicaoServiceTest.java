package br.com.fastshop.gan.fiscalentrada.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/** Valida o Passo 2 (GQTDPEDEDI) do algoritmo de edifat.prg:140-183. */
class QuantidadeSugeridaReposicaoServiceTest {

    private final QuantidadeSugeridaReposicaoService service = new QuantidadeSugeridaReposicaoService();

    @Test
    void calculaProporcionalmenteAosDiasDeCobertura() {
        BigDecimal resultado = service.calcular(
                true, new BigDecimal("7"), new BigDecimal("30"), new BigDecimal("60"), BigDecimal.ZERO);

        assertThat(resultado).isEqualByComparingTo("14");
    }

    @Test
    void somaVendaProjetadaComRupturaEVendaBruta() {
        BigDecimal resultado = service.calcular(
                true, new BigDecimal("10"), new BigDecimal("10"), new BigDecimal("50"), new BigDecimal("50"));

        assertThat(resultado).isEqualByComparingTo("100");
    }

    @Test
    void naoParticipaEdiRetornaZero() {
        BigDecimal resultado = service.calcular(
                false, new BigDecimal("7"), new BigDecimal("30"), new BigDecimal("60"), BigDecimal.ZERO);

        assertThat(resultado).isEqualByComparingTo("0");
    }

    @Test
    void diasDeCoberturaZeroOuNegativoRetornaZero() {
        assertThat(service.calcular(true, BigDecimal.ZERO, new BigDecimal("30"), new BigDecimal("60"), BigDecimal.ZERO))
                .isEqualByComparingTo("0");
        assertThat(service.calcular(true, new BigDecimal("-1"), new BigDecimal("30"), new BigDecimal("60"), BigDecimal.ZERO))
                .isEqualByComparingTo("0");
    }
}
