package br.com.fastshop.gan.parametros.celular.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.parametros.celular.domain.PrecoCelular;
import br.com.fastshop.gan.parametros.celular.repository.PrecoCelularRepository;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Valida o gatilho de desativação por esgotamento de rebate, equivalente a {@code DadosNfCel()}. */
class DesativacaoPorRebateEsgotadoServiceTest {

    @Test
    void desativaTodosOsPrecosVinculadosAoRebate() {
        PrecoCelularRepository repository = mock(PrecoCelularRepository.class);
        PrecoCelular p1 = new PrecoCelular("96", "PROD1", "VIVO", "PLANO1");
        p1.setAtivo(true);
        PrecoCelular p2 = new PrecoCelular("92", "PROD2", "VIVO", "PLANO1");
        p2.setAtivo(true);
        when(repository.findByCodigoRebate("REB1")).thenReturn(List.of(p1, p2));

        new DesativacaoPorRebateEsgotadoService(repository).desativarPorCodigoRebate("REB1");

        assertThat(p1.isAtivo()).isFalse();
        assertThat(p2.isAtivo()).isFalse();
        verify(repository).save(p1);
        verify(repository).save(p2);
    }
}
