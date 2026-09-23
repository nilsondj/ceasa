package br.com.fastshop.gan.assistenciatecnica.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.assistenciatecnica.domain.EventoFicha;
import br.com.fastshop.gan.assistenciatecnica.domain.FichaTecnica;
import br.com.fastshop.gan.assistenciatecnica.domain.LogFicha;
import br.com.fastshop.gan.assistenciatecnica.domain.StatusFicha;
import br.com.fastshop.gan.assistenciatecnica.repository.LogFichaRepository;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Valida arquivamento e recuperação da ficha técnica — equivalente aos 5 caminhos de
 * arquivamento e a {@code RecuperarFicha()}/{@code volta_status_eatec()}.
 */
class ArquivamentoFichaServiceTest {

    private GeraLogAtService geraLogAtService;
    private LogFichaRepository logFichaRepository;
    private ArquivamentoFichaService service;
    private FichaTecnica ficha;

    @BeforeEach
    void setUp() {
        geraLogAtService = mock(GeraLogAtService.class);
        logFichaRepository = mock(LogFichaRepository.class);
        service = new ArquivamentoFichaService(geraLogAtService, logFichaRepository);
        ficha = new FichaTecnica();
    }

    @Test
    void arquivarChamaGeraLogAtEMarcaFichaComoArquivada() {
        service.arquivar(ficha, EventoFicha.DEVOLUCAO_COMPRA, StatusFicha.ENCERRADA, "obs", "user");

        verify(geraLogAtService).registrarEvento(ficha, EventoFicha.DEVOLUCAO_COMPRA, StatusFicha.ENCERRADA,
                "obs", "user");
        assertThat(ficha.isArquivada()).isTrue();
        assertThat(ficha.getDataDestino()).isNotNull();
    }

    @Test
    void arquivarFichaJaArquivadaLancaExcecao() {
        ficha.setArquivada(true);

        assertThatThrownBy(() -> service.arquivar(ficha, EventoFicha.DEVOLUCAO_COMPRA, StatusFicha.ENCERRADA,
                "obs", "user")).isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void recuperarFichaNaoArquivadaLancaExcecao() {
        assertThatThrownBy(() -> service.recuperar(ficha, "user", null))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void recuperarRegravaOPenultimoParStatusEvento() {
        ficha.setArquivada(true);
        LogFicha ultimo = new LogFicha(); // o proprio evento de arquivamento
        ultimo.setSequencia(3);
        ultimo.setEvento(EventoFicha.DEVOLUCAO_COMPRA);
        ultimo.setStatus(StatusFicha.ENCERRADA);
        LogFicha penultimo = new LogFicha();
        penultimo.setSequencia(2);
        penultimo.setEvento(EventoFicha.TRIAGEM_REALIZADA);
        penultimo.setStatus(StatusFicha.TRIAGEM_CONCLUIDA);
        when(logFichaRepository.findByFichaOrderBySequenciaDesc(ficha)).thenReturn(List.of(ultimo, penultimo));

        service.recuperar(ficha, "user", null);

        assertThat(ficha.isArquivada()).isFalse();
        assertThat(ficha.getDataDestino()).isNull();
        verify(geraLogAtService).registrarEvento(eq(ficha), eq(EventoFicha.TRIAGEM_REALIZADA),
                eq(StatusFicha.TRIAGEM_CONCLUIDA),
                argThat(obs -> obs.startsWith("FICHA RECUPERADA POR user EM ")), eq("user"));
    }

    @Test
    void recuperarSemHistoricoSuficienteLancaExcecao() {
        ficha.setArquivada(true);
        LogFicha unico = new LogFicha();
        unico.setSequencia(1);
        when(logFichaRepository.findByFichaOrderBySequenciaDesc(ficha)).thenReturn(List.of(unico));

        assertThatThrownBy(() -> service.recuperar(ficha, "user", null))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void recuperarComObservacaoCustomizadaUsaTextoInformado() {
        ficha.setArquivada(true);
        LogFicha ultimo = new LogFicha();
        ultimo.setSequencia(2);
        LogFicha penultimo = new LogFicha();
        penultimo.setSequencia(1);
        penultimo.setEvento(EventoFicha.FICHA_CRIADA);
        penultimo.setStatus(StatusFicha.AGUARDANDO_TRIAGEM);
        when(logFichaRepository.findByFichaOrderBySequenciaDesc(ficha)).thenReturn(List.of(ultimo, penultimo));

        service.recuperar(ficha, "user", "Recuperado a pedido do gerente");

        verify(geraLogAtService).registrarEvento(ficha, EventoFicha.FICHA_CRIADA, StatusFicha.AGUARDANDO_TRIAGEM,
                "Recuperado a pedido do gerente", "user");
    }
}
