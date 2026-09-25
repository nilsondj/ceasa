package br.com.fastshop.gan.fiscalentrada.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.fiscalentrada.domain.StatusRebatePosicao;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/** Valida ret_stsreb() (ganlib2.prg:32362-32409) — prioridade exata de status. */
class StatusRebatePosicaoServiceTest {

    private final StatusRebatePosicaoService service = new StatusRebatePosicaoService();
    private final LocalDate hoje = LocalDate.of(2026, 6, 15);

    @Test
    void vigenteSemLimiteESemInterrupcaoEhAberto() {
        StatusRebatePosicao status = service.calcular(hoje.plusDays(10), hoje, 0, 0, false, false, false, false);

        assertThat(status).isEqualTo(StatusRebatePosicao.ABERTO);
    }

    @Test
    void ndEmitidaTemPrioridadeSobreCancelado() {
        StatusRebatePosicao status = service.calcular(hoje.minusDays(1), hoje, 100, 50, false, true, true, false);

        assertThat(status).isEqualTo(StatusRebatePosicao.ND_EMITIDA);
    }

    @Test
    void canceladaSemNdEmitida() {
        StatusRebatePosicao status = service.calcular(hoje.minusDays(1), hoje, 100, 50, false, false, true, false);

        assertThat(status).isEqualTo(StatusRebatePosicao.CANCELADO);
    }

    @Test
    void dataFimVencidaSemNdNemCancelamentoEhFinalizado() {
        StatusRebatePosicao status = service.calcular(hoje.minusDays(1), hoje, 0, 0, false, false, false, false);

        assertThat(status).isEqualTo(StatusRebatePosicao.FINALIZADO);
    }

    @Test
    void limiteEstouradoEhFinalizado() {
        StatusRebatePosicao status = service.calcular(hoje.plusDays(10), hoje, 100, 100, false, false, false, false);

        assertThat(status).isEqualTo(StatusRebatePosicao.FINALIZADO);
    }

    @Test
    void interrompidaEhFinalizada() {
        StatusRebatePosicao status = service.calcular(hoje.plusDays(10), hoje, 0, 0, true, false, false, false);

        assertThat(status).isEqualTo(StatusRebatePosicao.FINALIZADO);
    }

    @Test
    void flagRetroativaNaoTemEfeitoQuandoAbertoOuFinalizadoJaDecidiram() {
        // ABERTO/FINALIZADO são complementares (De Morgan) nas variáveis modeladas - RETROATIVO
        // nunca é alcançado nesta ordem de prioridade quando ND/cancelamento estão ausentes.
        StatusRebatePosicao vencidaRetroativa =
                service.calcular(hoje.minusDays(1), hoje, 0, 0, false, false, false, true);
        StatusRebatePosicao abertaRetroativa =
                service.calcular(hoje.plusDays(1), hoje, 0, 0, false, false, false, true);

        assertThat(vencidaRetroativa).isEqualTo(StatusRebatePosicao.FINALIZADO);
        assertThat(abertaRetroativa).isEqualTo(StatusRebatePosicao.ABERTO);
    }

    @Test
    void semLimiteZeroQuantidadeUsadaContaComoSemLimite() {
        StatusRebatePosicao status = service.calcular(hoje.plusDays(1), hoje, 0, 999, false, false, false, false);

        assertThat(status).isEqualTo(StatusRebatePosicao.ABERTO);
    }
}
