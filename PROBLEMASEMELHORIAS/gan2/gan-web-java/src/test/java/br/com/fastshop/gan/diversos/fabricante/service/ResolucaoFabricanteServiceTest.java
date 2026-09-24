package br.com.fastshop.gan.diversos.fabricante.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.diversos.fabricante.domain.Fabricante;
import br.com.fastshop.gan.diversos.fabricante.repository.FabricanteRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Valida a resolução de fabricante pelos 2 primeiros caracteres do código do produto. */
class ResolucaoFabricanteServiceTest {

    private FabricanteRepository repository;
    private ResolucaoFabricanteService service;

    @BeforeEach
    void setUp() {
        repository = mock(FabricanteRepository.class);
        service = new ResolucaoFabricanteService(repository);
    }

    @Test
    void resolvePelosDoisPrimeirosCaracteres() {
        when(repository.findById("SN")).thenReturn(Optional.of(new Fabricante("SN", "SONY")));

        String nome = service.resolverNomePorCodigoProduto("SN12345");

        assertThat(nome).isEqualTo("SONY");
    }

    @Test
    void fabricanteNaoEncontradoLancaExcecao() {
        when(repository.findById("XX")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.resolverNomePorCodigoProduto("XX999"))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void codigoDeProdutoMuitoCurtoLancaExcecao() {
        assertThatThrownBy(() -> service.resolverNomePorCodigoProduto("X"))
                .isInstanceOf(RegraNegocioException.class);
    }
}
