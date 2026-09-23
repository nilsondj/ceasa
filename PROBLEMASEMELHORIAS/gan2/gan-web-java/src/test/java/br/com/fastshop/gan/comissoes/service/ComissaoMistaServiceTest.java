package br.com.fastshop.gan.comissoes.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.comissoes.domain.CategoriaComissao;
import br.com.fastshop.gan.comissoes.domain.CicloApuracaoComissao;
import br.com.fastshop.gan.comissoes.domain.VigenciaComissaoMista;
import br.com.fastshop.gan.comissoes.repository.VigenciaComissaoMistaRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Valida ciclo de apuração, percentual por categoria e acréscimo de teto da Comissão Mista — ver
 * docs-claude/business-rules/05b-comissao-regua-extrato.md.
 */
class ComissaoMistaServiceTest {

    private VigenciaComissaoMistaRepository repository;
    private ComissaoMistaService service;

    @BeforeEach
    void setUp() {
        repository = mock(VigenciaComissaoMistaRepository.class);
        service = new ComissaoMistaService(repository);
    }

    @Test
    void diasDe1A23PertencemAoCicloIniciadoNoDia24DoMesAnterior() {
        CicloApuracaoComissao ciclo = service.calcularCiclo(LocalDate.of(2026, 3, 10));

        assertThat(ciclo.inicio()).isEqualTo(LocalDate.of(2026, 2, 24));
        assertThat(ciclo.fim()).isEqualTo(LocalDate.of(2026, 3, 23));
    }

    @Test
    void diasDe24EmDianteIniciamUmNovoCiclo() {
        CicloApuracaoComissao ciclo = service.calcularCiclo(LocalDate.of(2026, 3, 24));

        assertThat(ciclo.inicio()).isEqualTo(LocalDate.of(2026, 3, 24));
        assertThat(ciclo.fim()).isEqualTo(LocalDate.of(2026, 4, 23));
    }

    @Test
    void percentualPorCategoriaLeDaVigenciaAtiva() {
        VigenciaComissaoMista vigencia = vigencia();
        when(repository.buscarVigentesEm(any(), any())).thenReturn(List.of(vigencia));

        assertThat(service.percentualPorCategoria(CategoriaComissao.PRODUTO, LocalDate.of(2026, 3, 10)))
                .isEqualByComparingTo("2.0");
        assertThat(service.percentualPorCategoria(CategoriaComissao.SERVICO, LocalDate.of(2026, 3, 10)))
                .isEqualByComparingTo("3.5");
    }

    @Test
    void percentualSemVigenciaCadastradaLancaExcecao() {
        when(repository.buscarVigentesEm(any(), any())).thenReturn(List.of());

        assertThatThrownBy(() -> service.percentualPorCategoria(CategoriaComissao.PRODUTO, LocalDate.now()))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void acrescimoZeradoQuandoFaturamentoNaoUltrapassaTeto() {
        BigDecimal acrescimo = service.calcularAcrescimoTetoFaturamento(
                new BigDecimal("10000"), new BigDecimal("15000"), new BigDecimal("5"));

        assertThat(acrescimo).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void acrescimoCalculadoSobreOExcedente() {
        BigDecimal acrescimo = service.calcularAcrescimoTetoFaturamento(
                new BigDecimal("20000"), new BigDecimal("15000"), new BigDecimal("5"));

        // excedente = 5000; 5% de 5000 = 250.00
        assertThat(acrescimo).isEqualByComparingTo("250.00");
    }

    @Test
    void acrescimoPorDataBuscaPercentualDaVigencia() {
        VigenciaComissaoMista vigencia = vigencia();
        when(repository.buscarVigentesEm(any(), any())).thenReturn(List.of(vigencia));

        BigDecimal acrescimo = service.calcularAcrescimoTetoFaturamento(
                new BigDecimal("20000"), new BigDecimal("15000"), LocalDate.of(2026, 3, 10));

        // percentualExcedenteTeto da vigencia() é 10
        assertThat(acrescimo).isEqualByComparingTo("500.00");
    }

    private VigenciaComissaoMista vigencia() {
        VigenciaComissaoMista vigencia = new VigenciaComissaoMista();
        vigencia.setDataInicio(LocalDate.of(2026, 1, 1));
        vigencia.setDataFim(null);
        vigencia.setPercentualAcessorio(new BigDecimal("1.0"));
        vigencia.setPercentualProduto(new BigDecimal("2.0"));
        vigencia.setPercentualServico(new BigDecimal("3.5"));
        vigencia.setPercentualHabilitacao(new BigDecimal("4.0"));
        vigencia.setPercentualExcedenteTeto(new BigDecimal("10"));
        return vigencia;
    }
}
