package br.com.fastshop.gan.fiscalsaida.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.fiscalsaida.domain.FrNfe;
import br.com.fastshop.gan.fiscalsaida.domain.StatusFrNfe;
import org.junit.jupiter.api.Test;

/** Valida a proteção contra sobrescrita de status já autorizado, replicando a correção mais recente do legado. */
class GravaFrNfeServiceTest {

    private final GravaFrNfeService service = new GravaFrNfeService();

    @Test
    void atualizaStatusQuandoAindaNaoAutorizada() {
        FrNfe frNfe = new FrNfe();
        frNfe.setStatus(StatusFrNfe.AGUARDANDO_RETORNO);

        boolean atualizou = service.atualizarStatus(frNfe, StatusFrNfe.AUTORIZADA);

        assertThat(atualizou).isTrue();
        assertThat(frNfe.getStatus()).isEqualTo(StatusFrNfe.AUTORIZADA);
    }

    @Test
    void naoSobrescreveQuandoJaAutorizada() {
        FrNfe frNfe = new FrNfe();
        frNfe.setStatus(StatusFrNfe.AUTORIZADA);

        boolean atualizou = service.atualizarStatus(frNfe, StatusFrNfe.CONTINGENCIA);

        assertThat(atualizou).isFalse();
        assertThat(frNfe.getStatus()).isEqualTo(StatusFrNfe.AUTORIZADA);
    }

    @Test
    void prepararParaEmissaoLimpaCancelamentoEInutilizacaoAnteriores() {
        FrNfe frNfe = new FrNfe();
        frNfe.setStatus(StatusFrNfe.REJEITADA);
        frNfe.setStatCanc("2");
        frNfe.setStatInut("0");

        service.prepararParaEmissao(frNfe, StatusFrNfe.AGUARDANDO_RETORNO);

        assertThat(frNfe.getStatCanc()).isNull();
        assertThat(frNfe.getStatInut()).isNull();
        assertThat(frNfe.getDataEnvioCancelamento()).isNull();
        assertThat(frNfe.getDataEnvioInutilizacao()).isNull();
    }
}
