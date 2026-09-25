package br.com.fastshop.gan.fiscalsaida.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.fiscalsaida.domain.FrNfe;
import br.com.fastshop.gan.fiscalsaida.domain.NotaFiscalSaida;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/**
 * Valida o núcleo confirmado de {@code Cancela_NF()} e a correção estrutural: nota e FR_NFE são
 * atualizados juntos, nunca um sem o outro (correção do RITM0044085).
 */
class CancelamentoNotaFiscalSaidaServiceTest {

    private final CancelamentoNotaFiscalSaidaService service = new CancelamentoNotaFiscalSaidaService();

    private NotaFiscalSaida nota() {
        NotaFiscalSaida nota = new NotaFiscalSaida();
        nota.setDataSaida(LocalDate.now());
        return nota;
    }

    @Test
    void justificativaComMenosDe15CaracteresLancaExcecao() {
        assertThatThrownBy(() -> service.cancelar(nota(), new FrNfe(), "user1", "muito curta"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("15 caracteres");
    }

    @Test
    void cancelamentoMarcaNotaELimpaDataDeSaida() {
        NotaFiscalSaida nota = nota();

        service.cancelar(nota, new FrNfe(), "user1", "Cancelamento solicitado pelo cliente via SAC");

        assertThat(nota.isCancelada()).isTrue();
        assertThat(nota.getUsuarioCancelamento()).isEqualTo("user1");
        assertThat(nota.getDataSaida()).isNull();
    }

    @Test
    void cancelamentoAtualizaFrNfeNaMesmaChamada() {
        NotaFiscalSaida nota = nota();
        FrNfe frNfe = new FrNfe();
        String justificativa = "Cancelamento solicitado pelo cliente via SAC";

        service.cancelar(nota, frNfe, "user1", justificativa);

        assertThat(frNfe.getJustificativaCancelamento()).isEqualTo(justificativa);
        assertThat(frNfe.getMotivoCancelamento()).isEqualTo(justificativa);
        assertThat(frNfe.getDataEnvioCancelamento()).isEqualTo(LocalDate.now());
        assertThat(frNfe.getStatCanc()).isEqualTo("0");
    }
}
