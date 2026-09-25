package br.com.fastshop.gan.comissoes.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.comissoes.domain.ResultadoComissaoCruzadaAutomacao;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/** Valida os percentuais fixos de comissão cruzada Fast Life (ger_extrvend.prg:1239-1240,1466,1954,1998). */
class ComissaoCruzadaFastLifeServiceTest {

    private final ComissaoCruzadaFastLifeService service = new ComissaoCruzadaFastLifeService(
            new BigDecimal("1.1"), new BigDecimal("0.4"), new BigDecimal("0.2"), new BigDecimal("0.3"));

    @Test
    void automacaoCruzadaDivideEntreOrigemEDestino() {
        ResultadoComissaoCruzadaAutomacao resultado = service.calcularAutomacaoCruzada(new BigDecimal("1000"));

        assertThat(resultado.valorComissaoOrigem()).isEqualByComparingTo("11.00");
        assertThat(resultado.valorComissaoDestino()).isEqualByComparingTo("4.00");
    }

    @Test
    void coordenadorSoRecebeQuandoLinhaAutomacaoNaTabelaFl() {
        assertThat(service.calcularCoordenador(new BigDecimal("1000"), true)).isEqualByComparingTo("2.00");
        assertThat(service.calcularCoordenador(new BigDecimal("1000"), false)).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void representanteSoRecebeParaTabelasF7OuFl() {
        assertThat(service.calcularRepresentante(new BigDecimal("1000"), true)).isEqualByComparingTo("3.00");
        assertThat(service.calcularRepresentante(new BigDecimal("1000"), false)).isEqualByComparingTo(BigDecimal.ZERO);
    }
}
