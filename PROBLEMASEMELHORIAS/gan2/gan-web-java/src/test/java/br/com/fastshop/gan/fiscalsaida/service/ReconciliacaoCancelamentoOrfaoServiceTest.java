package br.com.fastshop.gan.fiscalsaida.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.fiscalsaida.domain.FrNfe;
import br.com.fastshop.gan.fiscalsaida.domain.NotaFiscalSaida;
import org.junit.jupiter.api.Test;

/** Valida a detecção de cancelamento órfão (RITM0044085): nota cancelada sem evento FR_NFE correspondente. */
class ReconciliacaoCancelamentoOrfaoServiceTest {

    private final ReconciliacaoCancelamentoOrfaoService service = new ReconciliacaoCancelamentoOrfaoService();

    @Test
    void notaNaoCanceladaNuncaEhOrfa() {
        NotaFiscalSaida nota = new NotaFiscalSaida();
        nota.setCancelada(false);

        assertThat(service.ehCancelamentoOrfao(nota, null)).isFalse();
    }

    @Test
    void notaCanceladaSemRegistroFrNfeEhOrfa() {
        NotaFiscalSaida nota = new NotaFiscalSaida();
        nota.setCancelada(true);

        assertThat(service.ehCancelamentoOrfao(nota, null)).isTrue();
    }

    @Test
    void notaCanceladaComStatCancPreenchidoNaoEhOrfa() {
        NotaFiscalSaida nota = new NotaFiscalSaida();
        nota.setCancelada(true);
        FrNfe frNfe = new FrNfe();
        frNfe.setStatCanc("1");
        frNfe.setJustificativaCancelamento("Cancelamento solicitado pelo cliente via SAC");

        assertThat(service.ehCancelamentoOrfao(nota, frNfe)).isFalse();
    }

    @Test
    void notaCanceladaComJustificativaCurtaEhOrfa() {
        NotaFiscalSaida nota = new NotaFiscalSaida();
        nota.setCancelada(true);
        FrNfe frNfe = new FrNfe();
        frNfe.setStatCanc("0");
        frNfe.setJustificativaCancelamento("curta");

        assertThat(service.ehCancelamentoOrfao(nota, frNfe)).isTrue();
    }

    @Test
    void notaComInutilizacaoEmAndamentoNuncaEhTratadaComoOrfaDeCancelamento() {
        NotaFiscalSaida nota = new NotaFiscalSaida();
        nota.setCancelada(true);
        FrNfe frNfe = new FrNfe();
        frNfe.setStatInut("0");

        assertThat(service.ehCancelamentoOrfao(nota, frNfe)).isFalse();
    }
}
