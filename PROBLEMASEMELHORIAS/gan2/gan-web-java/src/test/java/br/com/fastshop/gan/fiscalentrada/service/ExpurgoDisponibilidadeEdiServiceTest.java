package br.com.fastshop.gan.fiscalentrada.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/** Valida o expurgo de EDIDISP (ediimp.prg:198-212) — exige as DUAS datas antigas, não uma OU outra. */
class ExpurgoDisponibilidadeEdiServiceTest {

    private final ExpurgoDisponibilidadeEdiService service = new ExpurgoDisponibilidadeEdiService();
    private final LocalDate hoje = LocalDate.of(2026, 6, 15);

    @Test
    void ambasAsDatasAntigasEhElegivel() {
        assertThat(service.elegivelParaExpurgo(hoje.minusDays(40), hoje.minusDays(40), hoje)).isTrue();
    }

    @Test
    void apenasValidadeAntigaNaoEhElegivel() {
        assertThat(service.elegivelParaExpurgo(hoje.minusDays(40), hoje, hoje)).isFalse();
    }

    @Test
    void apenasNegociacaoAntigaNaoEhElegivel() {
        assertThat(service.elegivelParaExpurgo(hoje, hoje.minusDays(40), hoje)).isFalse();
    }

    @Test
    void nenhumaDataAntigaNaoEhElegivel() {
        assertThat(service.elegivelParaExpurgo(hoje, hoje, hoje)).isFalse();
    }
}
