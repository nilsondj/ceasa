package br.com.fastshop.gan.fiscalsaida.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.cadastros.domain.TipoPessoa;
import br.com.fastshop.gan.fiscalsaida.domain.ResultadoRetencaoIss;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/** Valida {@code PesqAliqISS()}: retenção de ISS na fonte. */
class RetencaoIssServiceTest {

    private final RetencaoIssService service = new RetencaoIssService();

    @Test
    void pessoaFisicaNuncaTemRetencao() {
        ResultadoRetencaoIss resultado = service.aplicar(
                TipoPessoa.FISICA, true, new BigDecimal("5"), new BigDecimal("1000"));

        assertThat(resultado.retido()).isFalse();
        assertThat(resultado.aliquotaRetida()).isNull();
        assertThat(resultado.valorIssRetido()).isNull();
    }

    @Test
    void tipoServicoNaoElegivelNaoTemRetencaoMesmoComAliquotaCadastrada() {
        ResultadoRetencaoIss resultado = service.aplicar(
                TipoPessoa.JURIDICA, false, new BigDecimal("5"), new BigDecimal("1000"));

        assertThat(resultado.retido()).isFalse();
    }

    @Test
    void semAliquotaCadastradaNaoTemRetencao() {
        ResultadoRetencaoIss resultado = service.aplicar(TipoPessoa.JURIDICA, true, null, new BigDecimal("1000"));

        assertThat(resultado.retido()).isFalse();
    }

    @Test
    void pessoaJuridicaElegivelComAliquotaCadastradaTemRetencaoCalculada() {
        ResultadoRetencaoIss resultado = service.aplicar(
                TipoPessoa.JURIDICA, true, new BigDecimal("5"), new BigDecimal("1000"));

        assertThat(resultado.retido()).isTrue();
        assertThat(resultado.aliquotaRetida()).isEqualByComparingTo("5");
        assertThat(resultado.valorIssRetido()).isEqualByComparingTo("50.00");
    }
}
