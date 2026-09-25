package br.com.fastshop.gan.fiscalentrada.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/** Valida ChkSaldoEDI() (ganlib4.prg:6011-6100). */
class GateVendaSaldoEdiServiceTest {

    private final GateVendaSaldoEdiService service = new GateVendaSaldoEdiService();

    @Test
    void saldoSuficienteLiberaVenda() {
        assertThat(service.saldoSuficiente(new BigDecimal("10"), new BigDecimal("5"), false)).isTrue();
        assertThat(service.saldoSuficiente(new BigDecimal("10"), new BigDecimal("10"), false)).isTrue();
    }

    @Test
    void saldoInsuficienteBloqueiaSemRegistroComLimiteDesativado() {
        assertThat(service.saldoSuficiente(new BigDecimal("3"), new BigDecimal("5"), false)).isFalse();
    }

    @Test
    void registroComLimiteDesativadoLiberaMesmoSemSaldo() {
        assertThat(service.saldoSuficiente(new BigDecimal("0"), new BigDecimal("5"), true)).isTrue();
    }
}
