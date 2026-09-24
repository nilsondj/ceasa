package br.com.fastshop.gan.listacasamento.homologacao.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/** Valida a hierarquia de fallback: dimensão física (MAT) tem prioridade; HCUB2 é fallback. */
class CubagemServiceTest {

    private final CubagemService service = new CubagemService();

    @Test
    void usaDimensaoFisicaQuandoDisponivel() {
        // 1000mm x 500mm x 400mm = 200_000_000 mm3 = 0.2 m3
        BigDecimal cubagem = service.calcular(new BigDecimal("1000"), new BigDecimal("500"),
                new BigDecimal("400"), new BigDecimal("99"), BigDecimal.ONE);

        assertThat(cubagem).isEqualByComparingTo("0.2");
    }

    @Test
    void usaFallbackDaFichaQuandoDimensaoFisicaEZero() {
        BigDecimal cubagem = service.calcular(BigDecimal.ZERO, new BigDecimal("500"),
                new BigDecimal("400"), new BigDecimal("0.15"), new BigDecimal("3"));

        assertThat(cubagem).isEqualByComparingTo("0.45");
    }
}
