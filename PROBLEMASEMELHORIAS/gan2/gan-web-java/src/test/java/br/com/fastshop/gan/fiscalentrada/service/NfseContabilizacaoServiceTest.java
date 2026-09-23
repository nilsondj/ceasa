package br.com.fastshop.gan.fiscalentrada.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.fiscalentrada.domain.ContextoContabilizacaoNfse;
import br.com.fastshop.gan.fiscalentrada.domain.ResultadoContabilizacaoNfse;
import org.junit.jupiter.api.Test;

/** Valida a contabilização pós-importação de RPS/NFS-e — equivalente a {@code NFEContabiliza()}. */
class NfseContabilizacaoServiceTest {

    private final NfseContabilizacaoService service = new NfseContabilizacaoService();

    @Test
    void notaNovaComNfeContabiliza() {
        ResultadoContabilizacaoNfse r = service.avaliar(
                new ContextoContabilizacaoNfse(false, 100, 0, "1", false));

        assertThat(r.deveContabilizar()).isTrue();
    }

    @Test
    void notaNovaComCancelamentoTambemContabiliza() {
        ResultadoContabilizacaoNfse r = service.avaliar(
                new ContextoContabilizacaoNfse(false, 0, 200, "1", false));

        assertThat(r.deveContabilizar()).isTrue();
    }

    @Test
    void notaSemNfeNemCancelamentoNaoContabiliza() {
        ResultadoContabilizacaoNfse r = service.avaliar(
                new ContextoContabilizacaoNfse(false, 0, 0, "1", false));

        assertThat(r.deveContabilizar()).isFalse();
    }

    @Test
    void notaJaContabilizadaComCancelamentoRecemChegadoContabilizaDeNovo() {
        ResultadoContabilizacaoNfse r = service.avaliar(
                new ContextoContabilizacaoNfse(true, 100, 200, "9", false));

        assertThat(r.deveContabilizar()).isTrue();
    }

    @Test
    void notaJaContabilizadaSemCancelamentoNaoContabilizaDeNovo() {
        ResultadoContabilizacaoNfse r = service.avaliar(
                new ContextoContabilizacaoNfse(true, 100, 0, "9", false));

        assertThat(r.deveContabilizar()).isFalse();
    }

    @Test
    void cartaoPosaContabilizaAvpJuntoQuandoContabiliza() {
        ResultadoContabilizacaoNfse r = service.avaliar(
                new ContextoContabilizacaoNfse(false, 100, 0, "1", true));

        assertThat(r.deveContabilizarAvp()).isTrue();
    }

    @Test
    void cartaoPosaNaoContabilizaAvpQuandoNaoHaContabilizacao() {
        ResultadoContabilizacaoNfse r = service.avaliar(
                new ContextoContabilizacaoNfse(false, 0, 0, "1", true));

        assertThat(r.deveContabilizarAvp()).isFalse();
    }

    @Test
    void status4ComNfeSemCancelamentoMudaParaStatus6() {
        ResultadoContabilizacaoNfse r = service.avaliar(
                new ContextoContabilizacaoNfse(false, 100, 0, "4", false));

        assertThat(r.novoStatus()).isEqualTo("6");
    }

    @Test
    void status4ComCancelamentoJaRegistradoNaoMudaStatus() {
        ResultadoContabilizacaoNfse r = service.avaliar(
                new ContextoContabilizacaoNfse(true, 100, 200, "4", false));

        assertThat(r.novoStatus()).isNull();
    }

    @Test
    void statusDiferenteDe4NuncaMuda() {
        ResultadoContabilizacaoNfse r = service.avaliar(
                new ContextoContabilizacaoNfse(false, 100, 0, "9", false));

        assertThat(r.novoStatus()).isNull();
    }
}
