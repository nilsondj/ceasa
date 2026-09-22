package br.com.fastshop.gan.catalogo.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.catalogo.domain.ComponenteConjunto;
import br.com.fastshop.gan.catalogo.domain.CustoConjuntoResultado;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Valida a agregação de custo de kit/conjunto — equivalente a {@code ccj()}
 * (`rpreco.prg:4180-4267`). Ver docs-claude/business-rules/06c-custo-reposicao-preco.md.
 */
class CustoConjuntoServiceTest {

    private final CustoConjuntoService service = new CustoConjuntoService();

    @Test
    void custoDoConjuntoESomaPonderadaDosComponentes() {
        ComponenteConjunto componenteA = new ComponenteConjunto(
                new BigDecimal("10.00"), new BigDecimal("9.00"), new BigDecimal("11.00"), new BigDecimal("2"));
        ComponenteConjunto componenteB = new ComponenteConjunto(
                new BigDecimal("5.00"), new BigDecimal("4.50"), new BigDecimal("5.50"), new BigDecimal("1"));

        CustoConjuntoResultado resultado = service.calcularCustoConjunto(List.of(componenteA, componenteB));

        // presente: 10*2 + 5*1 = 25
        assertThat(resultado.custoPresente()).isEqualByComparingTo("25.00");
        // avp: 9*2 + 4.5*1 = 22.5
        assertThat(resultado.custoAvp()).isEqualByComparingTo("22.50");
        // com juros: 11*2 + 5.5*1 = 27.5
        assertThat(resultado.custoComJuros()).isEqualByComparingTo("27.50");
    }

    @Test
    void listaVaziaEBloqueada() {
        assertThatThrownBy(() -> service.calcularCustoConjunto(List.of()))
                .isInstanceOf(RegraNegocioException.class);
        assertThatThrownBy(() -> service.calcularCustoConjunto(null))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void componenteComCustoNuloContaComoZero() {
        ComponenteConjunto componente = new ComponenteConjunto(null, null, null, new BigDecimal("3"));

        CustoConjuntoResultado resultado = service.calcularCustoConjunto(List.of(componente));

        assertThat(resultado.custoPresente()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(resultado.custoAvp()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(resultado.custoComJuros()).isEqualByComparingTo(BigDecimal.ZERO);
    }
}
