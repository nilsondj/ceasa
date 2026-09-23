package br.com.fastshop.gan.fiscalentrada.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.fiscalentrada.domain.ContextoImportacaoRps;
import br.com.fastshop.gan.fiscalentrada.domain.ResultadoImportacaoRps;
import br.com.fastshop.gan.fiscalentrada.domain.SituacaoNotaImportada;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/** Valida o processamento de linha de RPS — equivalente a {@code NFEImportaSaoPaulo()}. */
class ImportacaoRpsServiceTest {

    private final ImportacaoRpsService service = new ImportacaoRpsService();

    @Test
    void inscricaoMunicipalNaoEncontradaAbortaComMensagemExata() {
        ContextoImportacaoRps ctx = new ContextoImportacaoRps(false, true, SituacaoNotaImportada.VALIDA,
                123, LocalDate.now(), false);

        assertThatThrownBy(() -> service.processarLinha(ctx))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("Inscricao Municipal do Prestador nao encontrada");
    }

    @Test
    void rpsNaoEncontradoAbortaComMensagemExata() {
        ContextoImportacaoRps ctx = new ContextoImportacaoRps(true, false, SituacaoNotaImportada.VALIDA,
                123, LocalDate.now(), false);

        assertThatThrownBy(() -> service.processarLinha(ctx))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("RPS do Tomador nao encontrado");
    }

    @Test
    void notaValidaGravaNumeroNfseEData() {
        LocalDate data = LocalDate.of(2026, 3, 10);
        ContextoImportacaoRps ctx = new ContextoImportacaoRps(true, true, SituacaoNotaImportada.VALIDA,
                55555, data, false);

        ResultadoImportacaoRps resultado = service.processarLinha(ctx);

        assertThat(resultado.dispararCancelamento()).isFalse();
        assertThat(resultado.numeroNfse()).isEqualTo(55555L);
        assertThat(resultado.numeroNfseCancelamento()).isNull();
        assertThat(resultado.dataEmissaoNfse()).isEqualTo(data);
    }

    @Test
    void notaCanceladaAindaNaoCanceladaAntesDisparaCancelamento() {
        ContextoImportacaoRps ctx = new ContextoImportacaoRps(true, true, SituacaoNotaImportada.CANCELADA,
                777, LocalDate.now(), false);

        ResultadoImportacaoRps resultado = service.processarLinha(ctx);

        assertThat(resultado.dispararCancelamento()).isTrue();
        assertThat(resultado.numeroNfseCancelamento()).isEqualTo(777L);
        assertThat(resultado.numeroNfse()).isNull();
    }

    @Test
    void notaCanceladaQueJaEstavaCanceladaNaoDisparaCancelamentoDeNovo() {
        ContextoImportacaoRps ctx = new ContextoImportacaoRps(true, true, SituacaoNotaImportada.CANCELADA,
                777, LocalDate.now(), true);

        ResultadoImportacaoRps resultado = service.processarLinha(ctx);

        assertThat(resultado.dispararCancelamento()).isFalse();
        assertThat(resultado.numeroNfseCancelamento()).isEqualTo(777L);
    }
}
