package br.com.fastshop.gan.parametros.celular.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.parametros.celular.domain.ComissaoHabilitacaoCelular;
import br.com.fastshop.gan.parametros.celular.domain.PlanoCelular;
import br.com.fastshop.gan.parametros.celular.domain.PrecoCelular;
import br.com.fastshop.gan.parametros.celular.repository.ComissaoHabilitacaoCelularRepository;
import br.com.fastshop.gan.parametros.celular.repository.PlanoCelularRepository;
import br.com.fastshop.gan.parametros.celular.repository.PrecoCelularRepository;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Valida a cascata de {@code DesativarPlano()} — soft-deactivate com histórico vs. hard-delete sem histórico. */
class DesativarPlanoServiceTest {

    private PrecoCelularRepository precoCelularRepository;
    private ComissaoHabilitacaoCelularRepository comissaoHabilitacaoCelularRepository;
    private PlanoCelularRepository planoCelularRepository;
    private DesativarPlanoService service;

    @BeforeEach
    void setUp() {
        precoCelularRepository = mock(PrecoCelularRepository.class);
        comissaoHabilitacaoCelularRepository = mock(ComissaoHabilitacaoCelularRepository.class);
        planoCelularRepository = mock(PlanoCelularRepository.class);
        service = new DesativarPlanoService(precoCelularRepository, comissaoHabilitacaoCelularRepository,
                planoCelularRepository);
    }

    @Test
    void comHistoricoDePrecoDesativaSemExcluirFisicamente() {
        PrecoCelular preco = new PrecoCelular("96", "PROD1", "VIVO", "PLANO1");
        preco.setAtivo(true);
        when(precoCelularRepository.findByChaveOperadoraAndChaveTipoPlanoOperadora("VIVO", "PLANO1"))
                .thenReturn(List.of(preco));
        ComissaoHabilitacaoCelular comissao = new ComissaoHabilitacaoCelular("VIVO", "PLANO1");
        when(comissaoHabilitacaoCelularRepository.findByOperadoraAndTipoPlanoOperadoraAndAtivoTrue("VIVO", "PLANO1"))
                .thenReturn(List.of(comissao));

        service.desativar("VIVO", "PLANO1");

        assertThat(preco.isAtivo()).isFalse();
        assertThat(preco.getDataFim()).isNotNull();
        verify(precoCelularRepository).save(preco);
        assertThat(comissao.isAtivo()).isFalse();
        verify(comissaoHabilitacaoCelularRepository).save(comissao);
        verify(comissaoHabilitacaoCelularRepository, never()).deleteAll(any());
        verify(planoCelularRepository, never()).deleteById(any());
    }

    @Test
    void semHistoricoDePrecoExcluiFisicamenteComissaoEPlano() {
        when(precoCelularRepository.findByChaveOperadoraAndChaveTipoPlanoOperadora("VIVO", "PLANO1"))
                .thenReturn(List.of());
        ComissaoHabilitacaoCelular comissao = new ComissaoHabilitacaoCelular("VIVO", "PLANO1");
        when(comissaoHabilitacaoCelularRepository.findByOperadoraAndTipoPlanoOperadoraAndAtivoTrue("VIVO", "PLANO1"))
                .thenReturn(List.of(comissao));

        service.desativar("VIVO", "PLANO1");

        verify(comissaoHabilitacaoCelularRepository, times(1)).deleteAll(List.of(comissao));
        verify(planoCelularRepository, times(1)).deleteById(new PlanoCelular.Chave("VIVO", "PLANO1"));
    }

    @Test
    void jaInativoNaoEGravadoNovamente() {
        PrecoCelular preco = new PrecoCelular("96", "PROD1", "VIVO", "PLANO1");
        preco.setAtivo(false);
        when(precoCelularRepository.findByChaveOperadoraAndChaveTipoPlanoOperadora("VIVO", "PLANO1"))
                .thenReturn(List.of(preco));
        when(comissaoHabilitacaoCelularRepository.findByOperadoraAndTipoPlanoOperadoraAndAtivoTrue("VIVO", "PLANO1"))
                .thenReturn(List.of());

        service.desativar("VIVO", "PLANO1");

        verify(precoCelularRepository, never()).save(any());
    }
}
