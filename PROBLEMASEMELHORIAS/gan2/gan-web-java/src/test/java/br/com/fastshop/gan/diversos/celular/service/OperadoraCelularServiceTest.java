package br.com.fastshop.gan.diversos.celular.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.diversos.celular.domain.OperadoraCelular;
import br.com.fastshop.gan.diversos.celular.repository.OperadoraCelularRepository;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Valida a validação de operadora e o cálculo único de markdown (consolidando os 5 pontos duplicados do legado). */
class OperadoraCelularServiceTest {

    private OperadoraCelularRepository repository;
    private OperadoraCelularService service;

    @BeforeEach
    void setUp() {
        repository = mock(OperadoraCelularRepository.class);
        service = new OperadoraCelularService(repository);
    }

    @Test
    void operadoraNaoCadastradaLancaExcecao() {
        when(repository.findById("XPTO")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.validarOperadora("XPTO")).isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void operadoraCadastradaEValidada() {
        OperadoraCelular operadora = new OperadoraCelular("VIVO", new BigDecimal("12.50"));
        when(repository.findById("VIVO")).thenReturn(Optional.of(operadora));

        assertThat(service.validarOperadora("VIVO")).isEqualTo(operadora);
    }

    @Test
    void calculaMarkdownDividindoMargemPor100() {
        OperadoraCelular operadora = new OperadoraCelular("VIVO", new BigDecimal("12.50"));

        BigDecimal markdown = service.calcularMarkdownPosPago(operadora);

        assertThat(markdown).isEqualByComparingTo("0.1250");
    }
}
