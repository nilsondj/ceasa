package br.com.fastshop.gan.fiscalsaida.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Valida o prazo legal de cancelamento (24h padrão, 168h histórico pré-2011, exceções por UF). */
class PrazoCancelamentoServiceTest {

    private final PrazoCancelamentoService service = new PrazoCancelamentoService();

    @Test
    void notasAntesDoCortePre2011UsamPrazoHistoricoDe168Horas() {
        int prazo = service.prazoEmHoras(LocalDate.of(2011, 12, 28), "SP", 24, Map.of());

        assertThat(prazo).isEqualTo(168);
    }

    @Test
    void notasAposOCorteUsamPrazoPadraoQuandoSemExcecaoDeUf() {
        int prazo = service.prazoEmHoras(LocalDate.of(2020, 1, 1), "SP", 24, Map.of());

        assertThat(prazo).isEqualTo(24);
    }

    @Test
    void notasAposOCorteUsamPrazoDeExcecaoQuandoUfCadastrada() {
        int prazo = service.prazoEmHoras(LocalDate.of(2020, 1, 1), "PR", 24, Map.of("PR", 48));

        assertThat(prazo).isEqualTo(48);
    }

    @Test
    void prazoExcedidoQuandoDiferencaMaiorQueOLimite() {
        LocalDateTime retorno = LocalDateTime.of(2026, 1, 1, 10, 0);
        LocalDateTime agora = retorno.plusHours(25);

        assertThat(service.prazoExcedido(retorno, 24, agora)).isTrue();
    }

    @Test
    void prazoNaoExcedidoDentroDoLimite() {
        LocalDateTime retorno = LocalDateTime.of(2026, 1, 1, 10, 0);
        LocalDateTime agora = retorno.plusHours(23);

        assertThat(service.prazoExcedido(retorno, 24, agora)).isFalse();
    }

    @Test
    void usuarioNaListaDeExcecaoPodeIgnorarPrazo() {
        assertThat(service.podeIgnorarPrazo(true)).isTrue();
        assertThat(service.podeIgnorarPrazo(false)).isFalse();
    }
}
