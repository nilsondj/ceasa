package br.com.fastshop.gan.catalogo.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/** Valida o piso absoluto pelo custo (revetb.prg:754-757). */
class PisoAbsolutoPrecoServiceTest {

    private final PisoAbsolutoPrecoService service = new PisoAbsolutoPrecoService();

    @Test
    void precoAcimaOuIgualAoCustoNaoEAlterado() {
        BigDecimal resultado = service.aplicarPiso(new BigDecimal("150"), new BigDecimal("100"));

        assertThat(resultado).isEqualByComparingTo("150");
    }

    @Test
    void custoInteiroVirouPisoSemArredondarParaCima() {
        BigDecimal resultado = service.aplicarPiso(new BigDecimal("50"), new BigDecimal("100"));

        assertThat(resultado).isEqualByComparingTo("100");
    }

    @Test
    void fracaoMenorQueUmDecimoEDescartadaNaoArredondadaParaCima() {
        // int(100.05 + 0.9) = int(100.95) = 100, não 101 — replica a imprecisão literal do legado.
        BigDecimal resultado = service.aplicarPiso(new BigDecimal("50"), new BigDecimal("100.05"));

        assertThat(resultado).isEqualByComparingTo("100");
    }

    @Test
    void fracaoMaiorOuIgualAUmDecimoSobeParaOProximoInteiro() {
        // int(100.2 + 0.9) = int(101.1) = 101.
        BigDecimal resultado = service.aplicarPiso(new BigDecimal("50"), new BigDecimal("100.2"));

        assertThat(resultado).isEqualByComparingTo("101");
    }
}
