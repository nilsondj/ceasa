package br.com.fastshop.gan.assistenciatecnica.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.assistenciatecnica.domain.EventoFicha;
import br.com.fastshop.gan.assistenciatecnica.domain.FichaTecnica;
import br.com.fastshop.gan.assistenciatecnica.domain.LogFicha;
import br.com.fastshop.gan.assistenciatecnica.domain.StatusFicha;
import br.com.fastshop.gan.assistenciatecnica.repository.LogFichaRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Valida o motor único de transição — equivalente a {@code GeraLogAT()}. */
class GeraLogAtServiceTest {

    private LogFichaRepository repository;
    private GeraLogAtService service;
    private FichaTecnica ficha;

    @BeforeEach
    void setUp() {
        repository = mock(LogFichaRepository.class);
        service = new GeraLogAtService(repository);
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        ficha = new FichaTecnica();
    }

    @Test
    void primeiroEventoUsaSequenciaUmEAtualizaStatusDaFicha() {
        when(repository.findFirstByFichaOrderBySequenciaDesc(ficha)).thenReturn(Optional.empty());

        LogFicha log = service.registrarEvento(ficha, EventoFicha.FICHA_CRIADA, StatusFicha.AGUARDANDO_TRIAGEM,
                "obs", "usuario");

        assertThat(log.getSequencia()).isEqualTo(1);
        assertThat(ficha.getStatusFicha()).isEqualTo(StatusFicha.AGUARDANDO_TRIAGEM);
    }

    @Test
    void eventoSeguinteIncrementaSequenciaEFechaOAnterior() {
        LogFicha anterior = new LogFicha();
        anterior.setSequencia(3);
        when(repository.findFirstByFichaOrderBySequenciaDesc(ficha)).thenReturn(Optional.of(anterior));

        LogFicha novo = service.registrarEvento(ficha, EventoFicha.TRIAGEM_REALIZADA,
                StatusFicha.TRIAGEM_CONCLUIDA, "obs", "usuario");

        assertThat(novo.getSequencia()).isEqualTo(4);
        assertThat(anterior.getDataFim()).isNotNull();
    }

    @Test
    void naoSobrescreveDataFimJaFechadaDoLogAnterior() {
        LogFicha anterior = new LogFicha();
        anterior.setSequencia(1);
        java.time.LocalDateTime dataFimOriginal = java.time.LocalDateTime.of(2020, 1, 1, 0, 0);
        anterior.setDataFim(dataFimOriginal);
        when(repository.findFirstByFichaOrderBySequenciaDesc(ficha)).thenReturn(Optional.of(anterior));

        service.registrarEvento(ficha, EventoFicha.TRIAGEM_REALIZADA, StatusFicha.TRIAGEM_CONCLUIDA, "obs", "u");

        assertThat(anterior.getDataFim()).isEqualTo(dataFimOriginal);
    }

    @Test
    void statusEncerradaFechaAPropriaLinhaImediatamente() {
        when(repository.findFirstByFichaOrderBySequenciaDesc(ficha)).thenReturn(Optional.empty());

        LogFicha log = service.registrarEvento(ficha, EventoFicha.DEVOLUCAO_COMPRA, StatusFicha.ENCERRADA,
                "obs", "usuario");

        assertThat(log.getDataFim()).isNotNull();
        assertThat(log.getDataInicio()).isEqualTo(log.getDataFim());
    }

    @Test
    void sempreSalvaANovaLinhaDeLog() {
        when(repository.findFirstByFichaOrderBySequenciaDesc(ficha)).thenReturn(Optional.empty());

        service.registrarEvento(ficha, EventoFicha.FICHA_CRIADA, StatusFicha.AGUARDANDO_TRIAGEM, "obs", "u");

        verify(repository, times(1)).save(any());
    }
}
