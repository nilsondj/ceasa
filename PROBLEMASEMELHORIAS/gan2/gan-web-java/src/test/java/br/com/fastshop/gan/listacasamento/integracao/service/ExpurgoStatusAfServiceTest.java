package br.com.fastshop.gan.listacasamento.integracao.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.listacasamento.integracao.domain.RegistroStatusAf;
import br.com.fastshop.gan.listacasamento.integracao.repository.RegistroStatusAfRepository;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Valida o expurgo corrigido: só remove por idade registros já {@code enviado=true}; nunca apaga um
 * pendente, ao contrário do legado (`internet.prg:5622,5652-5660`).
 */
class ExpurgoStatusAfServiceTest {

    private RegistroStatusAfRepository repository;
    private ExpurgoStatusAfService service;

    @BeforeEach
    void setUp() {
        repository = mock(RegistroStatusAfRepository.class);
        service = new ExpurgoStatusAfService(repository);
    }

    @Test
    void expurgaSomenteEnviadosAntigosENuncaPendentes() {
        RegistroStatusAf enviadoAntigo = new RegistroStatusAf();
        when(repository.findByEnviadoTrueAndDataEnvioBefore(any())).thenReturn(List.of(enviadoAntigo));

        int total = service.expurgar(30);

        assertThat(total).isEqualTo(1);
        verify(repository).deleteAll(List.of(enviadoAntigo));
        verify(repository, never()).findByEnviadoFalseOrderByDataCriacaoAsc();
    }
}
