package br.com.fastshop.gan.rh.ponto.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.rh.ponto.domain.LiberacaoTac;
import br.com.fastshop.gan.rh.ponto.domain.TipoLiberacaoTac;
import br.com.fastshop.gan.rh.ponto.repository.LiberacaoTacRepository;
import br.com.fastshop.gan.rh.ponto.repository.LogLiberacaoHeRepository;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Valida {@code TAC_LiberarHE}: autoliberação sempre passa, liberação por gerente exige autorização. */
class LiberacaoHeServiceTest {

    private LiberacaoTacRepository liberacaoTacRepository;
    private LogLiberacaoHeRepository logRepository;
    private LiberacaoHeService service;

    @BeforeEach
    void setUp() {
        liberacaoTacRepository = mock(LiberacaoTacRepository.class);
        logRepository = mock(LogLiberacaoHeRepository.class);
        service = new LiberacaoHeService(liberacaoTacRepository, logRepository);
        when(liberacaoTacRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void autoliberacaoGravaLiberacaoHexELog() {
        LocalDateTime agora = LocalDateTime.of(2026, 9, 24, 18, 30);

        LiberacaoTac liberacao = service.autoliberar("123", "01", agora, 30, "usuario123");

        assertThat(liberacao.getTipo()).isEqualTo(TipoLiberacaoTac.HEX);
        assertThat(liberacao.getHoraInicioMinutos()).isEqualTo(18 * 60 + 30);
        assertThat(liberacao.getHoraFimMinutos()).isEqualTo(18 * 60 + 60);
        verify(logRepository, times(1)).save(any());
    }

    @Test
    void liberacaoPorGerenteSemAutorizacaoLancaExcecaoENaoGravaNada() {
        LocalDateTime agora = LocalDateTime.now();

        assertThatThrownBy(() -> service.liberarPorGerente("123", "01", agora, 30, "gerente1", false))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("nao autorizado");
        verify(liberacaoTacRepository, times(0)).save(any());
        verify(logRepository, times(0)).save(any());
    }

    @Test
    void liberacaoPorGerenteAutorizadaGravaNormalmente() {
        LocalDateTime agora = LocalDateTime.now();

        LiberacaoTac liberacao = service.liberarPorGerente("123", "01", agora, 30, "gerente1", true);

        assertThat(liberacao.getUsuarioConfig()).isEqualTo("gerente1");
        verify(liberacaoTacRepository, times(1)).save(any());
    }
}
