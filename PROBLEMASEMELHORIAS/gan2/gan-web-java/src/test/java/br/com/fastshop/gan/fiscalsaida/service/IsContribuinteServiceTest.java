package br.com.fastshop.gan.fiscalsaida.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.cadastros.domain.TipoPessoa;
import org.junit.jupiter.api.Test;

/**
 * Valida {@code IsContribuinte()} — versão vigente do código-fonte (última declaração da função,
 * sem os resíduos de merge conflict, ver Javadoc de {@link IsContribuinteService}).
 */
class IsContribuinteServiceTest {

    private final IsContribuinteService service = new IsContribuinteService();

    @Test
    void pessoaFisicaNuncaEhContribuinte() {
        boolean resultado = service.isContribuinte(TipoPessoa.FISICA, "123", false, false, false);

        assertThat(resultado).isFalse();
    }

    @Test
    void modoPadraoPjNaoIsentaEhContribuinte() {
        boolean resultado = service.isContribuinte(TipoPessoa.JURIDICA, null, false, false, false);

        assertThat(resultado).isTrue();
    }

    @Test
    void modoPadraoPjIsentaNaoEhContribuinte() {
        boolean resultado = service.isContribuinte(TipoPessoa.JURIDICA, null, true, false, false);

        assertThat(resultado).isFalse();
    }

    @Test
    void modoPafPjComIeValidaEhContribuinte() {
        boolean resultado = service.isContribuinte(TipoPessoa.JURIDICA, "123.456.789", false, true, false);

        assertThat(resultado).isTrue();
    }

    @Test
    void modoPafPjComIeVaziaNaoEhContribuinte() {
        boolean resultado = service.isContribuinte(TipoPessoa.JURIDICA, "", false, true, false);

        assertThat(resultado).isFalse();
    }

    @Test
    void modoPafPjComIeMarcadaIseNaoEhContribuinte() {
        boolean resultado = service.isContribuinte(TipoPessoa.JURIDICA, "ISE", false, true, false);

        assertThat(resultado).isFalse();
    }

    @Test
    void operadorLogisticoForcaContribuinteMesmoIsento() {
        boolean resultado = service.isContribuinte(TipoPessoa.JURIDICA, null, true, false, true);

        assertThat(resultado).isTrue();
    }

    @Test
    void operadorLogisticoNaoForcaParaPessoaFisica() {
        boolean resultado = service.isContribuinte(TipoPessoa.FISICA, null, false, false, true);

        assertThat(resultado).isFalse();
    }
}
