package br.com.fastshop.gan.financeiro.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.financeiro.domain.LiberacaoCredito;
import br.com.fastshop.gan.financeiro.domain.StatusCredito;
import br.com.fastshop.gan.financeiro.domain.TituloReceber;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Valida a máquina de estados do crédito — equivalente a {@code RetStatusCred}. */
class StatusCreditoServiceTest {

    private final StatusCreditoService service = new StatusCreditoService();

    @Test
    void tituloBaixadoEStatusBaixado() {
        TituloReceber titulo = new TituloReceber();
        titulo.setBaixado(true);

        assertThat(service.calcular(titulo, Optional.empty())).isEqualTo(StatusCredito.BAIXADO);
        assertThat(service.calcular(titulo, Optional.of(new LiberacaoCredito()))).isEqualTo(StatusCredito.BAIXADO);
    }

    @Test
    void tituloNaoBaixadoComLiberacaoEStatusLiberado() {
        TituloReceber titulo = new TituloReceber();
        titulo.setBaixado(false);

        assertThat(service.calcular(titulo, Optional.of(new LiberacaoCredito()))).isEqualTo(StatusCredito.LIBERADO);
    }

    @Test
    void tituloNaoBaixadoSemLiberacaoEStatusALiberar() {
        TituloReceber titulo = new TituloReceber();
        titulo.setBaixado(false);

        assertThat(service.calcular(titulo, Optional.empty())).isEqualTo(StatusCredito.A_LIBERAR);
    }
}
