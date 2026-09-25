package br.com.fastshop.gan.fiscalentrada.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/** Valida o prazo de 45 dias (art. 452) de devolução de venda (EST7_1B, gan_1.prg:17766-17796). */
class PrazoDevolucaoVendaServiceTest {

    private final PrazoDevolucaoVendaService service = new PrazoDevolucaoVendaService();

    @Test
    void dentroDoPrazoNaoBloqueia() {
        LocalDate venda = LocalDate.of(2026, 1, 1);
        LocalDate hoje = venda.plusDays(45);

        assertThat(service.prazoExcedido(venda, hoje, false)).isFalse();
    }

    @Test
    void foraDoPrazoBloqueiaUsuarioComum() {
        LocalDate venda = LocalDate.of(2026, 1, 1);
        LocalDate hoje = venda.plusDays(46);

        assertThat(service.prazoExcedido(venda, hoje, false)).isTrue();
    }

    @Test
    void usuarioNaListaDeExcecaoNuncaEBloqueado() {
        LocalDate venda = LocalDate.of(2026, 1, 1);
        LocalDate hoje = venda.plusDays(200);

        assertThat(service.prazoExcedido(venda, hoje, true)).isFalse();
    }

    @Test
    void podeZerarIcmsSoQuandoForaDoPrazoEUsuarioDeExcecao() {
        LocalDate venda = LocalDate.of(2026, 1, 1);
        LocalDate foraDoPrazo = venda.plusDays(46);
        LocalDate dentroDoPrazo = venda.plusDays(45);

        assertThat(service.podeZerarIcmsForaDoPrazo(venda, foraDoPrazo, true)).isTrue();
        assertThat(service.podeZerarIcmsForaDoPrazo(venda, foraDoPrazo, false)).isFalse();
        assertThat(service.podeZerarIcmsForaDoPrazo(venda, dentroDoPrazo, true)).isFalse();
    }
}
