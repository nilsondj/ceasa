package br.com.fastshop.gan.listacasamento.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.listacasamento.domain.ListaCasamento;
import br.com.fastshop.gan.listacasamento.domain.StatusListaCasamento;
import br.com.fastshop.gan.listacasamento.repository.ListaCasamentoRepository;
import br.com.fastshop.gan.listacasamento.repository.LogBloqueioListaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Valida {@code LC_BLOQUEIO()}: motivo obrigatório, chamada remota antes do espelho local, log. */
class BloqueioListaServiceTest {

    private ListaCasamentoRepository listaCasamentoRepository;
    private LogBloqueioListaRepository logBloqueioListaRepository;
    private GestaoCreditosClient gestaoCreditosClient;
    private BloqueioListaService service;

    @BeforeEach
    void setUp() {
        listaCasamentoRepository = mock(ListaCasamentoRepository.class);
        logBloqueioListaRepository = mock(LogBloqueioListaRepository.class);
        gestaoCreditosClient = mock(GestaoCreditosClient.class);
        service = new BloqueioListaService(listaCasamentoRepository, logBloqueioListaRepository);
    }

    private ListaCasamento lista() {
        ListaCasamento lista = new ListaCasamento();
        lista.setId(1L);
        lista.setContaCredito("CONTA-1");
        lista.setSituacao(StatusListaCasamento.ATIVA);
        return lista;
    }

    @Test
    void bloqueioSemMotivoLancaExcecaoENaoChamaGc() {
        ListaCasamento lista = lista();

        assertThatThrownBy(() -> service.bloquear(lista, "", "user1", gestaoCreditosClient))
                .isInstanceOf(RegraNegocioException.class);
        verify(gestaoCreditosClient, never()).bloquear(any(), any());
    }

    @Test
    void bloqueioComMotivoChamaGcGravaLogEAtualizaEspelhoLocal() {
        ListaCasamento lista = lista();

        service.bloquear(lista, "Suspeita de fraude", "user1", gestaoCreditosClient);

        verify(gestaoCreditosClient, times(1)).bloquear("CONTA-1", "Suspeita de fraude");
        verify(logBloqueioListaRepository, times(1)).save(any());
        assertThat(lista.isBloqueada()).isTrue();
        assertThat(lista.getSituacao()).isEqualTo(StatusListaCasamento.BLOQUEADA);
        verify(listaCasamentoRepository).save(lista);
    }

    @Test
    void desbloqueioComMotivoChamaGcEVoltaParaAtiva() {
        ListaCasamento lista = lista();
        lista.setBloqueada(true);
        lista.setSituacao(StatusListaCasamento.BLOQUEADA);

        service.desbloquear(lista, "Regularizado", "user1", gestaoCreditosClient);

        verify(gestaoCreditosClient, times(1)).desbloquear("CONTA-1", "Regularizado");
        assertThat(lista.isBloqueada()).isFalse();
        assertThat(lista.getSituacao()).isEqualTo(StatusListaCasamento.ATIVA);
    }
}
