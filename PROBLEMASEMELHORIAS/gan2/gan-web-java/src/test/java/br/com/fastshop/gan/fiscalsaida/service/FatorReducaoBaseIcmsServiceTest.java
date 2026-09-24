package br.com.fastshop.gan.fiscalsaida.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/** Valida {@code abc_icm()}: fator de redução/ampliação de base de cálculo do ICMS. */
class FatorReducaoBaseIcmsServiceTest {

    private final FatorReducaoBaseIcmsService service = new FatorReducaoBaseIcmsService();

    @Test
    void produtoImuneZeraOFator() {
        BigDecimal resultado = service.calcular(new BigDecimal("50"), true, false, false, false);

        assertThat(resultado).isEqualByComparingTo("0");
    }

    @Test
    void filialEspecialSempreFatorUm() {
        BigDecimal resultado = service.calcular(new BigDecimal("50"), false, true, false, false);

        assertThat(resultado).isEqualByComparingTo("1");
    }

    @Test
    void vendaInterestadualParaNaoContribuinteSemExcecaoZeraReducao() {
        BigDecimal resultado = service.calcular(new BigDecimal("50"), false, false, true, false);

        assertThat(resultado).isEqualByComparingTo("1");
    }

    @Test
    void vendaInterestadualComExcecaoAplicaReducaoNormalmente() {
        BigDecimal resultado = service.calcular(new BigDecimal("50"), false, false, true, true);

        assertThat(resultado).isEqualByComparingTo("0.5");
    }

    @Test
    void ebcNuloOuCemSignificaSemReducao() {
        assertThat(service.calcular(null, false, false, false, false)).isEqualByComparingTo("1");
        assertThat(service.calcular(new BigDecimal("100"), false, false, false, false)).isEqualByComparingTo("1");
        assertThat(service.calcular(BigDecimal.ZERO, false, false, false, false)).isEqualByComparingTo("1");
    }

    @Test
    void ebcMenorQueCemReduzABase() {
        // EBC=41.18 -> fator = (100-41.18)/100 = 0.5882
        BigDecimal resultado = service.calcular(new BigDecimal("41.18"), false, false, false, false);

        assertThat(resultado).isEqualByComparingTo("0.5882");
    }

    @Test
    void ebcMaiorQueCemAmpliaABase() {
        BigDecimal resultado = service.calcular(new BigDecimal("150"), false, false, false, false);

        assertThat(resultado).isEqualByComparingTo("1.5");
    }
}
