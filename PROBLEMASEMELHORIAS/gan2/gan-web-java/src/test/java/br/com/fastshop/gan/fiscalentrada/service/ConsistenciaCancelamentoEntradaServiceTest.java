package br.com.fastshop.gan.fiscalentrada.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.fiscalentrada.domain.ContextoConsistenciaCancelamentoEntrada;
import br.com.fastshop.gan.fiscalentrada.domain.ResultadoConsistenciaCancelamentoEntrada;
import br.com.fastshop.gan.fiscalentrada.domain.TipoDocumentoEntrada;
import org.junit.jupiter.api.Test;

/** Valida canc_dev.prg (seção 5.1) + Consiste_Canc_Entrada (seção 5.3). */
class ConsistenciaCancelamentoEntradaServiceTest {

    private final ConsistenciaCancelamentoEntradaService service = new ConsistenciaCancelamentoEntradaService();

    /** Contexto sem nenhuma condição bloqueante — todo teste parte daqui e só desvia o necessário. */
    private ContextoConsistenciaCancelamentoEntrada contextoLiberado(TipoDocumentoEntrada tipo) {
        return new ContextoConsistenciaCancelamentoEntrada(
                tipo,
                /* filialFba */ false,
                /* notaEspecificaFba */ false,
                /* filialWms */ false,
                /* confirmacaoWmsFornecida */ false,
                /* jaCancelado */ false,
                /* mesFiscalFechado */ false,
                /* mesEmissaoDiferenteDoAtual */ false,
                /* emitidaInternamente */ false,
                /* referenciaFrNfeEncontrada */ true,
                /* emContingencia */ false,
                /* emProcessamentoSefaz */ false,
                /* prazoLegalExcedido */ false,
                /* usuarioPodeIgnorarPrazo */ false,
                /* lancadaNoCaixa */ false,
                /* trocaVinculadaAindaAtiva */ false);
    }

    @Test
    void contextoTotalmenteLimpoLibera() {
        ResultadoConsistenciaCancelamentoEntrada resultado =
                service.validar(contextoLiberado(TipoDocumentoEntrada.DV), 24);

        assertThat(resultado.podeCancelar()).isTrue();
        assertThat(resultado.mensagemBloqueio()).isNull();
    }

    @Test
    void filialFbaBloqueiaAntesDeQualquerOutraChecagem() {
        ContextoConsistenciaCancelamentoEntrada ctx = new ContextoConsistenciaCancelamentoEntrada(
                TipoDocumentoEntrada.DV, true, false, false, false, false, false, false,
                false, true, false, false, false, false, false, false);

        ResultadoConsistenciaCancelamentoEntrada resultado = service.validar(ctx, 24);

        assertThat(resultado.podeCancelar()).isFalse();
        assertThat(resultado.mensagemBloqueio()).contains("portal Amazon");
    }

    @Test
    void wmsExigeConfirmacaoExplicita() {
        ContextoConsistenciaCancelamentoEntrada semConfirmacao = new ContextoConsistenciaCancelamentoEntrada(
                TipoDocumentoEntrada.DV, false, false, true, false, false, false, false,
                false, true, false, false, false, false, false, false);
        ContextoConsistenciaCancelamentoEntrada comConfirmacao = new ContextoConsistenciaCancelamentoEntrada(
                TipoDocumentoEntrada.DV, false, false, true, true, false, false, false,
                false, true, false, false, false, false, false, false);

        assertThat(service.validar(semConfirmacao, 24).podeCancelar()).isFalse();
        assertThat(service.validar(comConfirmacao, 24).podeCancelar()).isTrue();
    }

    @Test
    void jaCanceladoBloqueia() {
        ContextoConsistenciaCancelamentoEntrada ctx = new ContextoConsistenciaCancelamentoEntrada(
                TipoDocumentoEntrada.DV, false, false, false, false, true, false, false,
                false, true, false, false, false, false, false, false);

        assertThat(service.validar(ctx, 24).mensagemBloqueio()).isEqualTo("Documento ja' cancelado...");
    }

    @Test
    void prazoSefazSoChecadoQuandoEmitidaInternamenteENaoIsenta() {
        ContextoConsistenciaCancelamentoEntrada semReferencia = new ContextoConsistenciaCancelamentoEntrada(
                TipoDocumentoEntrada.DV, false, false, false, false, false, false, false,
                true, false, false, false, false, false, false, false);
        ResultadoConsistenciaCancelamentoEntrada resultado = service.validar(semReferencia, 24);
        assertThat(resultado.podeCancelar()).isFalse();
        assertThat(resultado.mensagemBloqueio()).contains("Referencia a NFe nao encontrada");
    }

    @Test
    void tiposMdER2SaoIsentosDaChecagemDePrazoSefaz() {
        ContextoConsistenciaCancelamentoEntrada semReferenciaMasIsento = new ContextoConsistenciaCancelamentoEntrada(
                TipoDocumentoEntrada.MD, false, false, false, false, false, false, false,
                true, false, false, false, false, false, false, false);

        assertThat(service.validar(semReferenciaMasIsento, 24).podeCancelar()).isTrue();
    }

    @Test
    void prazoLegalExcedidoBloqueiaSalvoUsuarioComBypass() {
        ContextoConsistenciaCancelamentoEntrada excedidoSemBypass = new ContextoConsistenciaCancelamentoEntrada(
                TipoDocumentoEntrada.DV, false, false, false, false, false, false, false,
                true, true, false, false, true, false, false, false);
        ContextoConsistenciaCancelamentoEntrada excedidoComBypass = new ContextoConsistenciaCancelamentoEntrada(
                TipoDocumentoEntrada.DV, false, false, false, false, false, false, false,
                true, true, false, false, true, true, false, false);

        assertThat(service.validar(excedidoSemBypass, 24).podeCancelar()).isFalse();
        assertThat(service.validar(excedidoComBypass, 24).podeCancelar()).isTrue();
    }

    @Test
    void lancadaNoCaixaSoBloqueiaTiposElegiveis() {
        ContextoConsistenciaCancelamentoEntrada dvLancada = new ContextoConsistenciaCancelamentoEntrada(
                TipoDocumentoEntrada.DV, false, false, false, false, false, false, false,
                false, true, false, false, false, false, true, false);
        ContextoConsistenciaCancelamentoEntrada cgLancada = new ContextoConsistenciaCancelamentoEntrada(
                TipoDocumentoEntrada.CG, false, false, false, false, false, false, false,
                false, true, false, false, false, false, true, false);

        assertThat(service.validar(dvLancada, 24).podeCancelar()).isFalse();
        assertThat(service.validar(cgLancada, 24).podeCancelar()).isTrue();
    }

    @Test
    void trocaVinculadaAtivaSoBloqueiaTiposElegiveis() {
        ContextoConsistenciaCancelamentoEntrada dvComTroca = new ContextoConsistenciaCancelamentoEntrada(
                TipoDocumentoEntrada.DV, false, false, false, false, false, false, false,
                false, true, false, false, false, false, false, true);
        ContextoConsistenciaCancelamentoEntrada cyComTroca = new ContextoConsistenciaCancelamentoEntrada(
                TipoDocumentoEntrada.CY, false, false, false, false, false, false, false,
                false, true, false, false, false, false, false, true);

        assertThat(service.validar(dvComTroca, 24).podeCancelar()).isFalse();
        assertThat(service.validar(cyComTroca, 24).podeCancelar()).isTrue();
    }
}
