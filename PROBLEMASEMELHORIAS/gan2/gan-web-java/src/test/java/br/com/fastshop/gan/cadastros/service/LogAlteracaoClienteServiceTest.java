package br.com.fastshop.gan.cadastros.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.cadastros.domain.LogAlteracaoCliente;
import br.com.fastshop.gan.cadastros.repository.LogAlteracaoClienteRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * Valida a auditoria de alterações de cliente (LOG_CLI) — em especial a correção do achado
 * "log não diferencial" da Fase 2 (§3.3).
 */
class LogAlteracaoClienteServiceTest {

    private LogAlteracaoClienteRepository repository;
    private LogAlteracaoClienteService service;

    @BeforeEach
    void setUp() {
        repository = mock(LogAlteracaoClienteRepository.class);
        service = new LogAlteracaoClienteService(repository);
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void valorRealmenteAlteradoGravaLog() {
        boolean gravou = service.registrarSeMudou("CLI001", "statusCadastro", "ATIVO", "BLOQUEADO_MANUAL",
                "gerente01", "BLOQUEIO_DESBLOQUEIO");

        assertThat(gravou).isTrue();
        ArgumentCaptor<LogAlteracaoCliente> captor = ArgumentCaptor.forClass(LogAlteracaoCliente.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getPessoaCodigo()).isEqualTo("CLI001");
        assertThat(captor.getValue().getValorAnterior()).isEqualTo("ATIVO");
        assertThat(captor.getValue().getValorNovo()).isEqualTo("BLOQUEADO_MANUAL");
        assertThat(captor.getValue().getDataHora()).isNotNull();
    }

    @Test
    void correcaoAchadoLogNaoDiferencial_valorInalteradoNaoGravaLog() {
        boolean gravou = service.registrarSeMudou("CLI001", "statusCadastro", "BLOQUEADO_MANUAL",
                "BLOQUEADO_MANUAL", "gerente01", "BLOQUEIO_DESBLOQUEIO");

        assertThat(gravou).isFalse();
        verify(repository, never()).save(any());
    }

    @Test
    void valorAnteriorNuloParaNovoPreenchidoGravaLog() {
        boolean gravou = service.registrarSeMudou("CLI001", "motivoBloqueio", null, "Fraude confirmada",
                "gerente01", "BLOQUEIO_DESBLOQUEIO");

        assertThat(gravou).isTrue();
    }

    @Test
    void ambosNulosNaoGravaLog() {
        boolean gravou = service.registrarSeMudou("CLI001", "motivoBloqueio", null, null,
                "gerente01", "BLOQUEIO_DESBLOQUEIO");

        assertThat(gravou).isFalse();
    }
}
