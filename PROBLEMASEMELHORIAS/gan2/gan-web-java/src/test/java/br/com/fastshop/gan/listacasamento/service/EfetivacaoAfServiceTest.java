package br.com.fastshop.gan.listacasamento.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.listacasamento.domain.ItemListaCasamento;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/** Valida {@code EfetivarAF()}: disponibilidade de entrega/instala e de pack, gravação de NAVULSO/NFAZ_RB. */
class EfetivacaoAfServiceTest {

    private final EfetivacaoAfService service = new EfetivacaoAfService();

    @Test
    void efetivacaoComTudoDisponivelGravaAfENavulsoENfazRb() {
        ItemListaCasamento item = new ItemListaCasamento();
        item.setCodigoProduto("PROD1");

        service.efetivar(item, true, true, false, 999L, "G", LocalDate.now());

        assertThat(item.getAf()).isEqualTo(999L);
        assertThat(item.isAvulso()).isTrue();
        assertThat(item.isAutorizacaoEfetivada()).isTrue();
    }

    @Test
    void semDisponibilidadeDeEntregaInstalaLancaExcecao() {
        ItemListaCasamento item = new ItemListaCasamento();
        item.setCodigoProduto("PROD1");

        assertThatThrownBy(() -> service.efetivar(item, false, true, false, 999L, "G", LocalDate.now()))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("entrega/instala");
    }

    @Test
    void semPackEProdutoForaDeLinhaLancaMensagemEspecifica() {
        ItemListaCasamento item = new ItemListaCasamento();
        item.setCodigoProduto("PROD-XYZ");

        assertThatThrownBy(() -> service.efetivar(item, true, false, true, 999L, "G", LocalDate.now()))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("PROD-XYZ")
                .hasMessageContaining("fora de linha");
    }

    @Test
    void semPackEProdutoNaoForaDeLinhaLancaMensagemGenerica() {
        ItemListaCasamento item = new ItemListaCasamento();
        item.setCodigoProduto("PROD1");

        assertThatThrownBy(() -> service.efetivar(item, true, false, false, 999L, "G", LocalDate.now()))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("falta de pack");
    }

    @Test
    void cancelamentoPelosNoivosZeraAfEAutorizacao() {
        ItemListaCasamento item = new ItemListaCasamento();
        item.setAf(999L);
        item.setAutorizacaoEfetivada(true);

        service.cancelarPelosNoivos(item);

        assertThat(item.getAf()).isNull();
        assertThat(item.isAutorizacaoEfetivada()).isFalse();
    }
}
