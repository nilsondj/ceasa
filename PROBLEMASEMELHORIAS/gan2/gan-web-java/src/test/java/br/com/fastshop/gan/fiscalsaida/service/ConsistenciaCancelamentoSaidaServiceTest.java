package br.com.fastshop.gan.fiscalsaida.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.fiscalsaida.domain.ContextoConsistenciaCancelamento;
import br.com.fastshop.gan.fiscalsaida.domain.ResultadoConsistenciaCancelamento;
import org.junit.jupiter.api.Test;

/** Valida {@code Consiste_Canc_Saida()}: curto-circuito na primeira condição bloqueante, na ordem do legado. */
class ConsistenciaCancelamentoSaidaServiceTest {

    private final ConsistenciaCancelamentoSaidaService service = new ConsistenciaCancelamentoSaidaService();

    /** Builder local só para os testes — evita 25 booleans posicionais sem nome nas chamadas. */
    private static final class Builder {
        boolean serieCupomEcfLegado;
        boolean tipoDocumentoEstornado;
        boolean dataAnteriorAoFechamentoMesFiscal;
        boolean mesEmissaoDiferenteDoAtual;
        boolean usuarioAutorizadoCancelarForaDoMes = true;
        boolean temPreRomaneioVinculado;
        boolean temDevolucaoParcial;
        boolean jaCancelada;
        boolean jaDevolvida;
        boolean tipoRetira = true;
        boolean jaExpedida;
        boolean temConhecimentoEmbarque;
        boolean tipoVfN1MfComRemessaEmitida;
        boolean tipoTaBlocoKComRetornoTbAbertO;
        boolean canalSat;
        boolean referenciaSatNaoEncontrada;
        boolean satJaAprovado;
        boolean satJaCanceladoOuInutilizado;
        boolean referenciaFrNfeNaoEncontrada;
        boolean emContingencia;
        boolean prazoLegalExcedido;
        boolean usuarioPodeIgnorarPrazo;
        boolean emProcessamento;
        boolean faturamentoComRemessaEmitida;
        boolean existeRemessaVinculadaMaisRecente;
        boolean temGarantiaComplementar;

        ContextoConsistenciaCancelamento build() {
            return new ContextoConsistenciaCancelamento(serieCupomEcfLegado, tipoDocumentoEstornado,
                    dataAnteriorAoFechamentoMesFiscal, mesEmissaoDiferenteDoAtual, usuarioAutorizadoCancelarForaDoMes,
                    temPreRomaneioVinculado, temDevolucaoParcial, jaCancelada, jaDevolvida, tipoRetira, jaExpedida,
                    temConhecimentoEmbarque, tipoVfN1MfComRemessaEmitida, tipoTaBlocoKComRetornoTbAbertO, canalSat,
                    referenciaSatNaoEncontrada, satJaAprovado, satJaCanceladoOuInutilizado,
                    referenciaFrNfeNaoEncontrada, emContingencia, prazoLegalExcedido, usuarioPodeIgnorarPrazo,
                    emProcessamento, faturamentoComRemessaEmitida, existeRemessaVinculadaMaisRecente,
                    temGarantiaComplementar);
        }
    }

    @Test
    void contextoLivrePermiteCancelamentoSemAlerta() {
        ResultadoConsistenciaCancelamento resultado = service.validar(new Builder().build(), 24);

        assertThat(resultado.podeCancelar()).isTrue();
        assertThat(resultado.alertaNaoBloqueante()).isNull();
    }

    @Test
    void jaCanceladaBloqueiaComMensagemLiteral() {
        Builder builder = new Builder();
        builder.jaCancelada = true;

        ResultadoConsistenciaCancelamento resultado = service.validar(builder.build(), 24);

        assertThat(resultado.podeCancelar()).isFalse();
        assertThat(resultado.mensagemBloqueio()).contains("NF.ja'cancelada");
    }

    @Test
    void emContingenciaBloqueiaCancelamento() {
        Builder builder = new Builder();
        builder.emContingencia = true;

        ResultadoConsistenciaCancelamento resultado = service.validar(builder.build(), 24);

        assertThat(resultado.podeCancelar()).isFalse();
        assertThat(resultado.mensagemBloqueio()).contains("modo de contingencia");
    }

    @Test
    void prazoExcedidoSemBypassBloqueiaComHorasNaMensagem() {
        Builder builder = new Builder();
        builder.prazoLegalExcedido = true;

        ResultadoConsistenciaCancelamento resultado = service.validar(builder.build(), 24);

        assertThat(resultado.podeCancelar()).isFalse();
        assertThat(resultado.mensagemBloqueio()).contains("24hrs");
    }

    @Test
    void prazoExcedidoComBypassNaoBloqueia() {
        Builder builder = new Builder();
        builder.prazoLegalExcedido = true;
        builder.usuarioPodeIgnorarPrazo = true;

        ResultadoConsistenciaCancelamento resultado = service.validar(builder.build(), 24);

        assertThat(resultado.podeCancelar()).isTrue();
    }

    @Test
    void satJaAprovadoBloqueiaSomenteQuandoCanalEhSat() {
        Builder builder = new Builder();
        builder.satJaAprovado = true;
        builder.canalSat = false;

        ResultadoConsistenciaCancelamento resultado = service.validar(builder.build(), 24);

        assertThat(resultado.podeCancelar()).isTrue();
    }

    @Test
    void satJaAprovadoBloqueiaQuandoCanalEhSat() {
        Builder builder = new Builder();
        builder.canalSat = true;
        builder.satJaAprovado = true;

        ResultadoConsistenciaCancelamento resultado = service.validar(builder.build(), 24);

        assertThat(resultado.podeCancelar()).isFalse();
        assertThat(resultado.mensagemBloqueio()).contains("modulo TROCAS");
    }

    @Test
    void garantiaComplementarLiberaComAlertaNaoBloqueante() {
        Builder builder = new Builder();
        builder.temGarantiaComplementar = true;

        ResultadoConsistenciaCancelamento resultado = service.validar(builder.build(), 24);

        assertThat(resultado.podeCancelar()).isTrue();
        assertThat(resultado.alertaNaoBloqueante()).contains("Gar.Complementar");
    }

    @Test
    void jaExpedidaBloqueiaSomenteQuandoNaoEhRetira() {
        Builder builder = new Builder();
        builder.jaExpedida = true;
        builder.tipoRetira = true;

        ResultadoConsistenciaCancelamento resultado = service.validar(builder.build(), 24);

        assertThat(resultado.podeCancelar()).isTrue();
    }
}
