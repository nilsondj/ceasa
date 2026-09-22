package br.com.fastshop.gan.catalogo.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.estoque.domain.Produto;
import br.com.fastshop.gan.estoque.domain.ProdutoId;
import br.com.fastshop.gan.estoque.repository.ProdutoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Valida o ciclo de vida de produto (fora de linha, substituído, bloqueio de pedido
 * antecipado) — ver docs-claude/business-rules/06a-cadastro-produto-mat.md.
 */
class CicloVidaProdutoServiceTest {

    private ProdutoRepository produtoRepository;
    private CicloVidaProdutoService service;
    private Produto produto;

    @BeforeEach
    void setUp() {
        produtoRepository = mock(ProdutoRepository.class);
        when(produtoRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        service = new CicloVidaProdutoService(produtoRepository);

        produto = new Produto();
        produto.setId(new ProdutoId("FS", "000000000001"));
    }

    @Test
    void marcarForaDeLinhaComSucesso() {
        Produto resultado = service.marcarForaDeLinha(produto, "FS000000000002");

        assertThat(resultado.isForaDeLinha()).isTrue();
        assertThat(resultado.getDataForaDeLinha()).isNotNull();
        assertThat(resultado.getSkuProdutoSubstituto()).isEqualTo("FS000000000002");
    }

    @Test
    void marcarForaDeLinhaSemSubstitutoENaoObrigatorio() {
        Produto resultado = service.marcarForaDeLinha(produto, null);

        assertThat(resultado.isForaDeLinha()).isTrue();
        assertThat(resultado.getSkuProdutoSubstituto()).isNull();
    }

    @Test
    void marcarProdutoJaForaDeLinhaComSubstitutoEBloqueado() {
        produto.setForaDeLinha(true);
        produto.setSkuProdutoSubstituto("FS000000000002");

        assertThatThrownBy(() -> service.marcarForaDeLinha(produto, "FS000000000003"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("ja incluso na lista de fora de linha");
    }

    @Test
    void reverterForaDeLinhaLimpaCamposMasNaoAlteraSubstituido() {
        produto.setForaDeLinha(true);
        produto.setDataForaDeLinha(java.time.LocalDate.now());
        produto.setSkuProdutoSubstituto("FS000000000002");
        produto.setSubstituido(true);

        Produto resultado = service.reverterForaDeLinha(produto);

        assertThat(resultado.isForaDeLinha()).isFalse();
        assertThat(resultado.getDataForaDeLinha()).isNull();
        assertThat(resultado.getSkuProdutoSubstituto()).isNull();
        assertThat(resultado.isSubstituido()).isTrue(); // não alterado, mesmo comportamento do legado
    }

    @Test
    void reativarSubstituidoComSucesso() {
        produto.setSubstituido(true);

        Produto resultado = service.reativarSubstituido(produto);

        assertThat(resultado.isSubstituido()).isFalse();
    }

    @Test
    void reativarProdutoQueJaEstaAtivoEBloqueado() {
        produto.setSubstituido(false);

        assertThatThrownBy(() -> service.reativarSubstituido(produto))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("ja esta' ativo");
    }

    @Test
    void reativarNaoAlteraForaDeLinhaNemSubstituto() {
        produto.setSubstituido(true);
        produto.setForaDeLinha(true);
        produto.setSkuProdutoSubstituto("FS000000000002");

        Produto resultado = service.reativarSubstituido(produto);

        assertThat(resultado.isForaDeLinha()).isTrue();
        assertThat(resultado.getSkuProdutoSubstituto()).isEqualTo("FS000000000002");
    }

    @Test
    void statusDoisLigaBloqueioPedidoAntecipado() {
        Produto resultado = service.atualizarBloqueioPedidoAntecipado(produto, 2);
        assertThat(resultado.isBloqueioPedidoAntecipado()).isTrue();
    }

    @Test
    void statusDiferenteDeDoisDesligaBloqueioPedidoAntecipado() {
        produto.setBloqueioPedidoAntecipado(true);

        Produto resultado = service.atualizarBloqueioPedidoAntecipado(produto, 0);

        assertThat(resultado.isBloqueioPedidoAntecipado()).isFalse();
    }
}
