package br.com.fastshop.gan.cadastros.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import br.com.fastshop.gan.cadastros.domain.Pessoa;
import br.com.fastshop.gan.cadastros.domain.StatusCadastro;
import br.com.fastshop.gan.cadastros.exception.PessoaBloqueadaException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Valida a consolidação dos quatro mecanismos de bloqueio documentados em
 * docs-claude/business-rules/01a-cliente-fornecedor-credito.md — em especial a regra de
 * precedência (bloqueio manual nunca é sobrescrito por um processo automático) que substitui a
 * inconsistência de {@code RSTATUS} encontrada no legado.
 */
class CreditoServiceTest {

    private LogAlteracaoClienteService logAlteracaoClienteService;
    private CreditoService creditoService;
    private Pessoa pessoa;

    @BeforeEach
    void setUp() {
        logAlteracaoClienteService = mock(LogAlteracaoClienteService.class);
        creditoService = new CreditoService(logAlteracaoClienteService);
        pessoa = new Pessoa();
        pessoa.setCodigo("CLI001");
        pessoa.setStatusCadastro(StatusCadastro.ATIVO);
    }

    @Test
    void pessoaAtivaPodeVender() {
        creditoService.verificarPodeVender(pessoa);
        // não lança exceção
    }

    @Test
    void bloqueioManualImpedeVenda() {
        creditoService.bloquearManualmente(pessoa, "Cliente em litígio", "gerente01");

        assertThat(pessoa.getStatusCadastro()).isEqualTo(StatusCadastro.BLOQUEADO_MANUAL);
        assertThatThrownBy(() -> creditoService.verificarPodeVender(pessoa))
                .isInstanceOf(PessoaBloqueadaException.class);
    }

    @Test
    void desbloqueioManualReativaCadastro() {
        creditoService.bloquearManualmente(pessoa, "motivo", "gerente01");
        creditoService.desbloquearManualmente(pessoa, "gerente01");

        assertThat(pessoa.getStatusCadastro()).isEqualTo(StatusCadastro.ATIVO);
        assertThat(pessoa.getMotivoBloqueio()).isNull();
    }

    @Test
    void recalculoDeInadimplenciaBloqueiaQuandoHaTitulosVencidos() {
        creditoService.recalcularBloqueioPorInadimplencia(pessoa, true);

        assertThat(pessoa.getStatusCadastro()).isEqualTo(StatusCadastro.BLOQUEADO_CREDITO);
    }

    @Test
    void recalculoDeInadimplenciaLiberaQuandoNaoHaMaisTitulosVencidos() {
        creditoService.recalcularBloqueioPorInadimplencia(pessoa, true);
        creditoService.recalcularBloqueioPorInadimplencia(pessoa, false);

        assertThat(pessoa.getStatusCadastro()).isEqualTo(StatusCadastro.ATIVO);
    }

    @Test
    void bloqueioAutomaticoDeCreditoNaoSobrescreveBloqueioManual() {
        creditoService.bloquearManualmente(pessoa, "Fraude confirmada", "gerente01");
        creditoService.recalcularBloqueioPorInadimplencia(pessoa, true);

        assertThat(pessoa.getStatusCadastro()).isEqualTo(StatusCadastro.BLOQUEADO_MANUAL);
    }

    @Test
    void liberacaoAutomaticaDeCreditoNaoDesfazBloqueioManual() {
        creditoService.recalcularBloqueioPorInadimplencia(pessoa, true);
        creditoService.bloquearManualmente(pessoa, "Suspeita de fraude", "gerente01");
        // Inadimplência foi quitada, mas o bloqueio manual deve permanecer.
        creditoService.recalcularBloqueioPorInadimplencia(pessoa, false);

        assertThat(pessoa.getStatusCadastro()).isEqualTo(StatusCadastro.BLOQUEADO_MANUAL);
    }

    @Test
    void spcSerasaNaoSobrescreveNemELimpoPeloRecalculoDeCredito() {
        creditoService.atualizarStatusSpcSerasa(pessoa, true);
        creditoService.recalcularBloqueioPorInadimplencia(pessoa, false);

        assertThat(pessoa.getStatusCadastro()).isEqualTo(StatusCadastro.BLOQUEADO_SPC_SERASA);
    }

    @Test
    void operacaoInterestadualNaoPermitidaLancaExcecao() {
        assertThatThrownBy(() ->
                creditoService.verificarBloqueioOperacaoInterestadual(pessoa, "SP", "RJ", false))
                .isInstanceOf(PessoaBloqueadaException.class);
    }

    @Test
    void operacaoNaoInterestadualNuncaEBloqueada() {
        creditoService.verificarBloqueioOperacaoInterestadual(pessoa, "SP", "SP", false);
        // não lança exceção
    }

    @Test
    void bloqueioManualRegistraLogDeAuditoria() {
        creditoService.bloquearManualmente(pessoa, "Cliente em litígio", "gerente01");

        verify(logAlteracaoClienteService).registrarSeMudou("CLI001", "statusCadastro",
                "ATIVO", "BLOQUEADO_MANUAL", "gerente01", "BLOQUEIO_DESBLOQUEIO");
    }

    @Test
    void recalculoAutomaticoSemMudancaDeEstadoChamaLogComValorAnteriorIgualAoNovo() {
        // A checagem "não grava se não mudou" é responsabilidade de LogAlteracaoClienteService
        // (ver LogAlteracaoClienteServiceTest) — aqui validamos que CreditoService sempre informa
        // o valor anterior correto, permitindo que aquele serviço filtre a chamada sem efeito.
        creditoService.recalcularBloqueioPorInadimplencia(pessoa, true);
        creditoService.recalcularBloqueioPorInadimplencia(pessoa, true); // já bloqueado, sem mudança real

        verify(logAlteracaoClienteService, times(2)).registrarSeMudou(any(), any(), any(), any(), any(), any());
        verify(logAlteracaoClienteService).registrarSeMudou("CLI001", "statusCadastro",
                "BLOQUEADO_CREDITO", "BLOQUEADO_CREDITO", "SISTEMA", "BLOQUEIO_DESBLOQUEIO");
    }

    @Test
    void interestadualNaoGravaLogPorNaoAlterarEstadoPersistido() {
        try {
            creditoService.verificarBloqueioOperacaoInterestadual(pessoa, "SP", "RJ", false);
        } catch (PessoaBloqueadaException e) {
            // esperado
        }

        verify(logAlteracaoClienteService, never()).registrarSeMudou(any(), any(), any(), any(), any(), any());
    }
}
