package br.com.fastshop.gan.assistenciatecnica.service;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import br.com.fastshop.gan.assistenciatecnica.domain.EventoFicha;
import br.com.fastshop.gan.assistenciatecnica.domain.FichaTecnica;
import br.com.fastshop.gan.assistenciatecnica.domain.StatusFicha;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Valida orçamento de conserto — equivalente a {@code OrcamentoAT()}. */
class OrcamentoAtServiceTest {

    private GeraLogAtService geraLogAtService;
    private OrcamentoAtService service;
    private FichaTecnica ficha;

    @BeforeEach
    void setUp() {
        geraLogAtService = mock(GeraLogAtService.class);
        service = new OrcamentoAtService(geraLogAtService);
        ficha = new FichaTecnica();
    }

    @Test
    void lancarGravaEventoOrcamentoLancadoComStatusEmAprovacao() {
        service.lancar(ficha, "R$ 150 pecas + R$ 50 mao de obra", "tecnico");

        verify(geraLogAtService).registrarEvento(ficha, EventoFicha.ORCAMENTO_LANCADO,
                StatusFicha.EM_APROVACAO_ORCAMENTO, "R$ 150 pecas + R$ 50 mao de obra", "tecnico");
    }

    @Test
    void aprovarGravaEventoOrcamentoAprovadoVoltandoParaTriagemConcluida() {
        service.aprovar(ficha, "qualquerUsuario");

        verify(geraLogAtService).registrarEvento(ficha, EventoFicha.ORCAMENTO_APROVADO,
                StatusFicha.TRIAGEM_CONCLUIDA, "Orcamento aprovado", "qualquerUsuario");
    }
}
