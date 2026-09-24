package br.com.fastshop.gan.parametros.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/** Valida a proteção "maior valor entre gravado e recalculado" de {@code sffillDoccobArray()}. */
class ReconciliacaoTotaisFaturaServiceTest {

    private final ReconciliacaoTotaisFaturaService service = new ReconciliacaoTotaisFaturaService();

    @Test
    void usaOGravadoQuandoMaiorQueORecalculado() {
        var resultado = service.reconciliar(10, 8, new BigDecimal("500.00"), new BigDecimal("300.00"));

        assertThat(resultado.quantidadeConhecimentos()).isEqualTo(10);
        assertThat(resultado.valorFatura()).isEqualByComparingTo("500.00");
    }

    @Test
    void usaORecalculadoQuandoMaiorQueOGravado() {
        var resultado = service.reconciliar(5, 12, new BigDecimal("200.00"), new BigDecimal("450.00"));

        assertThat(resultado.quantidadeConhecimentos()).isEqualTo(12);
        assertThat(resultado.valorFatura()).isEqualByComparingTo("450.00");
    }

    @Test
    void valoresIguaisPermanecemIguais() {
        var resultado = service.reconciliar(7, 7, new BigDecimal("100.00"), new BigDecimal("100.00"));

        assertThat(resultado.quantidadeConhecimentos()).isEqualTo(7);
        assertThat(resultado.valorFatura()).isEqualByComparingTo("100.00");
    }
}
