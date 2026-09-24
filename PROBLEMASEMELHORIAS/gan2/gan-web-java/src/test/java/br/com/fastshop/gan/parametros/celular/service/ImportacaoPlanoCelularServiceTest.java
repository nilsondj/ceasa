package br.com.fastshop.gan.parametros.celular.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.diversos.celular.domain.OperadoraCelular;
import br.com.fastshop.gan.diversos.celular.repository.OperadoraCelularRepository;
import br.com.fastshop.gan.parametros.celular.domain.LinhaImportacaoPlano;
import br.com.fastshop.gan.parametros.celular.domain.PlanoCelular;
import br.com.fastshop.gan.parametros.celular.repository.PlanoCelularRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Valida a importação "tudo ou nada" de planos de celular. */
class ImportacaoPlanoCelularServiceTest {

    private OperadoraCelularRepository operadoraCelularRepository;
    private PlanoCelularRepository planoCelularRepository;
    private DesativarPlanoService desativarPlanoService;
    private ImportacaoPlanoCelularService service;

    @BeforeEach
    void setUp() {
        operadoraCelularRepository = mock(OperadoraCelularRepository.class);
        planoCelularRepository = mock(PlanoCelularRepository.class);
        desativarPlanoService = mock(DesativarPlanoService.class);
        service = new ImportacaoPlanoCelularService(new ValidacaoImportacaoPlanoService(),
                operadoraCelularRepository, planoCelularRepository, desativarPlanoService);
        when(operadoraCelularRepository.findById("VIVO")).thenReturn(Optional.of(new OperadoraCelular("VIVO", BigDecimal.TEN)));
        when(planoCelularRepository.findById(any())).thenReturn(Optional.empty());
    }

    @Test
    void arquivoValidoGravaTodasAsLinhas() {
        LinhaImportacaoPlano linha1 = new LinhaImportacaoPlano("VIVO", "PLANO1", "S", "R", "S", "3", new BigDecimal("50.00"));
        LinhaImportacaoPlano linha2 = new LinhaImportacaoPlano("VIVO", "PLANO2", "S", "O", "N", "1", new BigDecimal("80.00"));

        service.importarArquivo(List.of(linha1, linha2));

        verify(planoCelularRepository, times(2)).save(any());
        verify(desativarPlanoService, never()).desativar(any(), any());
    }

    @Test
    void planoDesativadoDisparaDesativarPlanoService() {
        LinhaImportacaoPlano linha = new LinhaImportacaoPlano("VIVO", "PLANO1", "N", "R", "S", "3", new BigDecimal("50.00"));

        service.importarArquivo(List.of(linha));

        verify(desativarPlanoService).desativar("VIVO", "PLANO1");
    }

    @Test
    void arquivoComUmaLinhaInvalidaNaoGravaNenhumaLinha() {
        LinhaImportacaoPlano valida = new LinhaImportacaoPlano("VIVO", "PLANO1", "S", "R", "S", "3", new BigDecimal("50.00"));
        LinhaImportacaoPlano invalida = new LinhaImportacaoPlano("VIVO", "PLANO2", "X", "R", "S", "3", new BigDecimal("50.00"));

        assertThatThrownBy(() -> service.importarArquivo(List.of(valida, invalida)))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("Plano Ativo Invalido");
        verify(planoCelularRepository, never()).save(any());
    }

    @Test
    void planoExistenteEAtualizadoNaoDuplicado() {
        PlanoCelular existente = new PlanoCelular("VIVO", "PLANO1");
        when(planoCelularRepository.findById(new PlanoCelular.Chave("VIVO", "PLANO1"))).thenReturn(Optional.of(existente));
        LinhaImportacaoPlano linha = new LinhaImportacaoPlano("VIVO", "PLANO1", "S", "R", "S", "3", new BigDecimal("60.00"));

        service.importarArquivo(List.of(linha));

        verify(planoCelularRepository).save(existente);
    }
}
