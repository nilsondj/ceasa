package br.com.fastshop.gan.trocas.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.trocas.repository.DevolucaoParcialRepository;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Valida o controle de saldo de devolução — equivalente a {@code verif_s2()} em
 * `trocas.prg`, ver docs-claude/data-model/03-trocas-devolucoes-garantias.md#frsdv.
 */
class SaldoDevolucaoServiceTest {

    private DevolucaoParcialRepository repository;
    private SaldoDevolucaoService service;

    @BeforeEach
    void setUp() {
        repository = mock(DevolucaoParcialRepository.class);
        service = new SaldoDevolucaoService(repository);
    }

    @Test
    void saldoDisponivelDescontaOQueJaFoiDevolvido() {
        when(repository.somaDevolvido("123", "01", "01", "PROD1")).thenReturn(new BigDecimal("2"));

        BigDecimal saldo = service.saldoDisponivel("123", "01", "01", "PROD1", new BigDecimal("5"));

        assertThat(saldo).isEqualByComparingTo("3");
    }

    @Test
    void notaJaDevolvidaIntegralmenteEBloqueada() {
        when(repository.somaDevolvido("123", "01", "01", "PROD1")).thenReturn(new BigDecimal("5"));

        assertThatThrownBy(() -> service.validarQuantidadeDisponivel(
                "123", "01", "01", "PROD1", BigDecimal.ONE, new BigDecimal("5")))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("devolvida integralmente");
    }

    @Test
    void quantidadeSolicitadaMaiorQueSaldoEBloqueada() {
        when(repository.somaDevolvido("123", "01", "01", "PROD1")).thenReturn(new BigDecimal("2"));

        assertThatThrownBy(() -> service.validarQuantidadeDisponivel(
                "123", "01", "01", "PROD1", new BigDecimal("4"), new BigDecimal("5")))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("excede o saldo disponível");
    }

    @Test
    void quantidadeDentroDoSaldoEAceita() {
        when(repository.somaDevolvido("123", "01", "01", "PROD1")).thenReturn(new BigDecimal("2"));

        service.validarQuantidadeDisponivel("123", "01", "01", "PROD1", new BigDecimal("3"), new BigDecimal("5"));
        // não lança exceção
    }
}
