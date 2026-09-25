package br.com.fastshop.gan.fiscalentrada.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/** Valida a janela de retenção mínima de 60 dias de AtuBaseSAP() (libcontabil.prg:71-82). */
class JanelaExpurgoFsapctbServiceTest {

    private final JanelaExpurgoFsapctbService service = new JanelaExpurgoFsapctbService();
    private final LocalDate hoje = LocalDate.of(2026, 6, 15);

    @Test
    void arquivoMaisAntigoQueSessentaDiasEhUsadoComoCorte() {
        LocalDate arquivoAntigo = hoje.minusDays(90);

        assertThat(service.calcularDataCorte(arquivoAntigo, hoje)).isEqualTo(arquivoAntigo);
    }

    @Test
    void arquivoMaisRecenteQueSessentaDiasForcaCorteParaSessentaDias() {
        LocalDate arquivoRecente = hoje.minusDays(10);

        assertThat(service.calcularDataCorte(arquivoRecente, hoje)).isEqualTo(hoje.minusDays(60));
    }
}
