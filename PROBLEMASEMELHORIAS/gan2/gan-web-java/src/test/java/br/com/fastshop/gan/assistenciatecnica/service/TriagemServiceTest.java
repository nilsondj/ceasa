package br.com.fastshop.gan.assistenciatecnica.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.assistenciatecnica.domain.EventoFicha;
import br.com.fastshop.gan.assistenciatecnica.domain.FichaTecnica;
import br.com.fastshop.gan.assistenciatecnica.domain.StatusFicha;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Valida triagem/retriagem — equivalente a {@code TriagemAT()}. */
class TriagemServiceTest {

    private GeraLogAtService geraLogAtService;
    private TriagemService service;
    private FichaTecnica ficha;

    @BeforeEach
    void setUp() {
        geraLogAtService = mock(GeraLogAtService.class);
        service = new TriagemService(geraLogAtService);
        ficha = new FichaTecnica();
        ficha.setStatusFicha(StatusFicha.AGUARDANDO_TRIAGEM);
    }

    @Test
    void primeiraTriagemGravaEventoTriagemRealizada() {
        service.classificar(ficha, 2, true, "Dentro do prazo", false, "user");

        assertThat(ficha.isTriada()).isTrue();
        assertThat(ficha.getClassificacaoTriagem()).isEqualTo(2);
        assertThat(ficha.getDentroRegra()).isEqualTo("S");
        verify(geraLogAtService).registrarEvento(ficha, EventoFicha.TRIAGEM_REALIZADA,
                StatusFicha.TRIAGEM_CONCLUIDA, "Dentro do prazo", "user");
    }

    @Test
    void fichaEmTerceirosBloqueiaTriagem() {
        ficha.setStatusFicha(StatusFicha.EM_TERCEIROS);

        assertThatThrownBy(() -> service.classificar(ficha, 1, true, "motivo", false, "user"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("terceiros");
    }

    @Test
    void fichaJaTriadaSemPermissaoNaoPodeSerReclassificada() {
        ficha.setTriada(true);

        assertThatThrownBy(() -> service.classificar(ficha, 3, false, "motivo", false, "user"))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void fichaComDoacaoSacSoAceitaClasse1SemPermissaoEspecial() {
        ficha.setDoacaoSac(true);

        assertThatThrownBy(() -> service.classificar(ficha, 2, true, "motivo", false, "user"))
                .isInstanceOf(RegraNegocioException.class);

        service.classificar(ficha, 1, true, "motivo", false, "user");
        assertThat(ficha.getClassificacaoTriagem()).isEqualTo(1);
    }

    @Test
    void doacaoSacComPermissaoEspecialAceitaOutraClasse() {
        ficha.setDoacaoSac(true);

        service.classificar(ficha, 2, true, "motivo", true, "user");

        assertThat(ficha.getClassificacaoTriagem()).isEqualTo(2);
    }

    @Test
    void motivoObrigatorio() {
        assertThatThrownBy(() -> service.classificar(ficha, 1, true, "  ", false, "user"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("motivo");
    }

    @Test
    void primeiraRetriagemMoveClassificacaoParaCampoAnterior() {
        ficha.setTriada(true);
        ficha.setClassificacaoTriagem(1);

        service.classificar(ficha, 3, true, "motivo", true, "user");

        assertThat(ficha.getClassificacaoTriagemAnterior()).isEqualTo(1);
        assertThat(ficha.getClassificacaoTriagem()).isEqualTo(3);
        assertThat(ficha.isRetriada()).isTrue();
        verify(geraLogAtService).registrarEvento(eq(ficha), eq(EventoFicha.RETRIAGEM_REALIZADA), any(), any(), any());
    }

    @Test
    void segundaRetriagemNaoSobrescreveCampoAnteriorJaCongelado() {
        ficha.setTriada(true);
        ficha.setRetriada(true);
        ficha.setClassificacaoTriagem(3);
        ficha.setClassificacaoTriagemAnterior(1);

        service.classificar(ficha, 5, true, "motivo", true, "user");

        assertThat(ficha.getClassificacaoTriagemAnterior()).isEqualTo(1); // congelado, nao vira 3
        assertThat(ficha.getClassificacaoTriagem()).isEqualTo(5);
    }

    @Test
    void retriagemSemMudarClassificacaoGravaEventoTriagemNaoRetriagem() {
        ficha.setTriada(true);
        ficha.setClassificacaoTriagem(2);

        service.classificar(ficha, 2, true, "so atualizando observacao", true, "user");

        verify(geraLogAtService).registrarEvento(eq(ficha), eq(EventoFicha.TRIAGEM_REALIZADA), any(), any(), any());
    }
}
