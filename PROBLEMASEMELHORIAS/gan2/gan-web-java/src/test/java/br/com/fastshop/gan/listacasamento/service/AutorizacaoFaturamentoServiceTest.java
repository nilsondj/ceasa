package br.com.fastshop.gan.listacasamento.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.listacasamento.domain.ItemListaCasamento;
import br.com.fastshop.gan.listacasamento.domain.ResultadoValidacaoAf;
import org.junit.jupiter.api.Test;

/** Valida {@code lstPodeAFDEV()}: item livre, já retirado, AF já confirmada, e as regras de devolução. */
class AutorizacaoFaturamentoServiceTest {

    private final AutorizacaoFaturamentoService service = new AutorizacaoFaturamentoService();

    @Test
    void itemSemAfNemRemessaEstaLivre() {
        ItemListaCasamento item = new ItemListaCasamento();

        ResultadoValidacaoAf resultado = service.validarParaAf(item);

        assertThat(resultado.livre()).isTrue();
        assertThat(resultado.requerConfirmacaoDeSubstituicao()).isFalse();
    }

    @Test
    void itemJaRetiradoLancaExcecao() {
        ItemListaCasamento item = new ItemListaCasamento();
        item.setNotaFiscalRemessa(123L);

        assertThatThrownBy(() -> service.validarParaAf(item))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("ja foi retirado");
    }

    @Test
    void itemComAfConfirmadaRequerConfirmacaoMasNaoBloqueia() {
        ItemListaCasamento item = new ItemListaCasamento();
        item.setAf(555L);
        item.setAutorizacaoEfetivada(true);

        ResultadoValidacaoAf resultado = service.validarParaAf(item);

        assertThat(resultado.livre()).isTrue();
        assertThat(resultado.requerConfirmacaoDeSubstituicao()).isTrue();
        assertThat(resultado.mensagem()).contains("555");
    }

    @Test
    void itemComAfAindaNaoConfirmadaEstaLivre() {
        ItemListaCasamento item = new ItemListaCasamento();
        item.setAf(555L);
        item.setAutorizacaoEfetivada(false);

        assertThat(service.validarParaAf(item).requerConfirmacaoDeSubstituicao()).isFalse();
    }

    @Test
    void devolucaoComFilialDesativadaLancaExcecao() {
        ItemListaCasamento item = new ItemListaCasamento();

        assertThatThrownBy(() -> service.validarParaDevolucao(item, true, true))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("desativada");
    }

    @Test
    void devolucaoComEntregaJaAutorizadaLancaExcecaoRedirecionandoParaTrocas() {
        ItemListaCasamento item = new ItemListaCasamento();
        item.setAutorizacaoEfetivada(true);

        assertThatThrownBy(() -> service.validarParaDevolucao(item, false, true))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("Trocas");
    }

    @Test
    void devolucaoComNfNaoAprovadaPelaSefazLancaExcecao() {
        ItemListaCasamento item = new ItemListaCasamento();

        assertThatThrownBy(() -> service.validarParaDevolucao(item, false, false))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("SEFAZ");
    }

    @Test
    void devolucaoValidaNaoLancaExcecao() {
        ItemListaCasamento item = new ItemListaCasamento();

        service.validarParaDevolucao(item, false, true);
    }
}
