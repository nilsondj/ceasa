package br.com.fastshop.gan.assistenciatecnica.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.assistenciatecnica.domain.FichaTecnica;
import br.com.fastshop.gan.assistenciatecnica.repository.FichaTecnicaRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Valida a criação de ficha técnica: duplicidade de série e filtro anti-fraude de série "fake". */
class CriacaoFichaServiceTest {

    private FichaTecnicaRepository repository;
    private GeraLogAtService geraLogAtService;
    private CriacaoFichaService service;

    @BeforeEach
    void setUp() {
        repository = mock(FichaTecnicaRepository.class);
        geraLogAtService = mock(GeraLogAtService.class);
        service = new CriacaoFichaService(repository, geraLogAtService);
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(repository.findByEmpresaAndFilialAndCodigoProdutoAndNumeroSerieAndArquivadaFalse(any(), any(), any(), any()))
                .thenReturn(Optional.empty());
        when(repository.findByEmpresaAndFilialAndCodigoProdutoAndNumeroSerieAndArquivadaTrue(any(), any(), any(), any()))
                .thenReturn(Optional.empty());
    }

    @Test
    void criaComSucessoQuandoSerieValidaESemDuplicidade() {
        FichaTecnica ficha = service.criar(1, "01", "000123", "SN9827364", "E", "C", "user");

        assertThat(ficha.getNumeroSerie()).isEqualTo("SN9827364");
        assertThat(ficha.getCodigoProduto()).isEqualTo("000123");
    }

    @Test
    void serieComTodosCaracteresIguaisEInvalida() {
        assertThatThrownBy(() -> service.criar(1, "01", "000123", "111111", "E", "C", "user"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("nao e valido");
        assertThatThrownBy(() -> service.criar(1, "01", "000123", "AAAAA", "E", "C", "user"))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void serieSequenciaNumericaAscendenteEInvalida() {
        assertThatThrownBy(() -> service.criar(1, "01", "000123", "12345", "E", "C", "user"))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void serieSequenciaNumericaDescendenteEInvalida() {
        assertThatThrownBy(() -> service.criar(1, "01", "000123", "54321", "E", "C", "user"))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void serieVaziaEInvalida() {
        assertThatThrownBy(() -> service.criar(1, "01", "000123", "", "E", "C", "user"))
                .isInstanceOf(RegraNegocioException.class);
        assertThatThrownBy(() -> service.criar(1, "01", "000123", null, "E", "C", "user"))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void fichaJaExistenteAtivaBloqueiaCriacao() {
        when(repository.findByEmpresaAndFilialAndCodigoProdutoAndNumeroSerieAndArquivadaFalse(1, "01", "000123", "SN9827364"))
                .thenReturn(Optional.of(new FichaTecnica()));

        assertThatThrownBy(() -> service.criar(1, "01", "000123", "SN9827364", "E", "C", "user"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("ja existente");
    }

    @Test
    void fichaJaExistenteArquivadaBloqueiaCriacao() {
        when(repository.findByEmpresaAndFilialAndCodigoProdutoAndNumeroSerieAndArquivadaTrue(1, "01", "000123", "SN9827364"))
                .thenReturn(Optional.of(new FichaTecnica()));

        assertThatThrownBy(() -> service.criar(1, "01", "000123", "SN9827364", "E", "C", "user"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("RESOLVIDOS");
    }
}
