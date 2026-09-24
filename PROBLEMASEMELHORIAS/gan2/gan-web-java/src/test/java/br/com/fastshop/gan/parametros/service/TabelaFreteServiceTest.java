package br.com.fastshop.gan.parametros.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.parametros.domain.TabelaFrete;
import br.com.fastshop.gan.parametros.repository.TabelaFreteRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Valida a cascata de 4 níveis de {@code ExisteTabelaFrete()}. */
class TabelaFreteServiceTest {

    private TabelaFreteRepository repository;
    private TabelaFreteService service;

    @BeforeEach
    void setUp() {
        repository = mock(TabelaFreteRepository.class);
        service = new TabelaFreteService(repository);
    }

    @Test
    void aceitaMatchExatoQuandoExiste() {
        TabelaFrete exato = new TabelaFrete();
        when(repository.findByEmpresaAndFilialAndTabelaAndTipoTransporte(1, "01", "96", "FP"))
                .thenReturn(Optional.of(exato));

        Optional<TabelaFrete> resultado = service.buscar(1, "01", "96", "FP");

        assertThat(resultado).contains(exato);
    }

    @Test
    void caiParaFilialCoringaQuandoExatoNaoExiste() {
        when(repository.findByEmpresaAndFilialAndTabelaAndTipoTransporte(1, "01", "96", "FP"))
                .thenReturn(Optional.empty());
        TabelaFrete filialCoringa = new TabelaFrete();
        when(repository.findByEmpresaAndFilialAndTabelaAndTipoTransporte(1, "**", "96", "FP"))
                .thenReturn(Optional.of(filialCoringa));

        Optional<TabelaFrete> resultado = service.buscar(1, "01", "96", "FP");

        assertThat(resultado).contains(filialCoringa);
    }

    @Test
    void caiParaCuringaTotalQuandoNadaMaisExiste() {
        when(repository.findByEmpresaAndFilialAndTabelaAndTipoTransporte(1, "01", "96", "FP"))
                .thenReturn(Optional.empty());
        when(repository.findByEmpresaAndFilialAndTabelaAndTipoTransporte(1, "**", "96", "FP"))
                .thenReturn(Optional.empty());
        when(repository.findByEmpresaAndFilialAndTabelaAndTipoTransporte(1, "01", "**", "FP"))
                .thenReturn(Optional.empty());
        TabelaFrete curingaTotal = new TabelaFrete();
        when(repository.findByEmpresaAndFilialAndTabelaAndTipoTransporte(1, "**", "**", "FP"))
                .thenReturn(Optional.of(curingaTotal));

        Optional<TabelaFrete> resultado = service.buscar(1, "01", "96", "FP");

        assertThat(resultado).contains(curingaTotal);
    }

    @Test
    void retornaVazioQuandoNenhumNivelEncontraRegistro() {
        when(repository.findByEmpresaAndFilialAndTabelaAndTipoTransporte(1, "01", "96", "FP"))
                .thenReturn(Optional.empty());
        when(repository.findByEmpresaAndFilialAndTabelaAndTipoTransporte(1, "**", "96", "FP"))
                .thenReturn(Optional.empty());
        when(repository.findByEmpresaAndFilialAndTabelaAndTipoTransporte(1, "01", "**", "FP"))
                .thenReturn(Optional.empty());
        when(repository.findByEmpresaAndFilialAndTabelaAndTipoTransporte(1, "**", "**", "FP"))
                .thenReturn(Optional.empty());

        assertThat(service.buscar(1, "01", "96", "FP")).isEmpty();
    }
}
