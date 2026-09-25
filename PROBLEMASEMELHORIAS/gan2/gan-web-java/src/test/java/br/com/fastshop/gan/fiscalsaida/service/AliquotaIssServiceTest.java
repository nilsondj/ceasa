package br.com.fastshop.gan.fiscalsaida.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/**
 * Valida a fonte única de alíquota de ISS: nunca cai para um fallback silencioso (5%, 2%
 * hardcoded etc.) — falha de forma visível quando não há cadastro.
 */
class AliquotaIssServiceTest {

    private final AliquotaIssService service = new AliquotaIssService();

    @Test
    void retornaAliquotaCadastrada() {
        BigDecimal resultado = service.resolver(new BigDecimal("3.5"));

        assertThat(resultado).isEqualByComparingTo("3.5");
    }

    @Test
    void semCadastroFalhaDeFormaVisivelEmVezDeAssumirCincoPorCento() {
        assertThatThrownBy(() -> service.resolver(null))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("Faltam parametros para geracao de NFS");
    }
}
