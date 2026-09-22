package br.com.fastshop.gan.catalogo.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.catalogo.domain.CodigoBarras;
import br.com.fastshop.gan.catalogo.repository.CodigoBarrasRepository;
import br.com.fastshop.gan.estoque.domain.Produto;
import br.com.fastshop.gan.estoque.domain.ProdutoId;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Valida o algoritmo de dígito verificador corrigido (equivalente ao {@code digean2()} do
 * legado, nunca ao {@code digean()} com bug documentado) e a checagem de duplicidade
 * bidirecional — ver docs-claude/business-rules/06a-cadastro-produto-mat.md.
 */
class CodigoBarrasServiceTest {

    private CodigoBarrasRepository repository;
    private CodigoBarrasService service;
    private Produto produtoA;
    private Produto produtoB;

    @BeforeEach
    void setUp() {
        repository = mock(CodigoBarrasRepository.class);
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        service = new CodigoBarrasService(repository);

        produtoA = new Produto();
        produtoA.setId(new ProdutoId("FS", "000000000001"));
        produtoB = new Produto();
        produtoB.setId(new ProdutoId("FS", "000000000002"));
    }

    @Test
    void digitoVerificadorDeEanConhecidoValidoEComputadoCorretamente() {
        // EAN-13 real e válido, usado como vetor de teste do algoritmo padrão.
        assertThat(service.validarDigitoVerificador("4006381333931")).isTrue();
    }

    @Test
    void digitoVerificadorInvalidoERejeitado() {
        assertThat(service.validarDigitoVerificador("4006381333930")).isFalse();
    }

    @Test
    void eanComTamanhoErradoEInvalido() {
        assertThat(service.validarDigitoVerificador("123")).isFalse();
    }

    @Test
    void eanInternoGeradoTemPrefixoFixoETrezeDigitosEValidaCorretamente() {
        String ean = service.gerarEanInterno(42);

        assertThat(ean).hasSize(13);
        assertThat(ean).startsWith("78999999");
        assertThat(service.validarDigitoVerificador(ean)).isTrue();
    }

    @Test
    void sequencialForaDaFaixaEBloqueado() {
        assertThatThrownBy(() -> service.gerarEanInterno(10000)).isInstanceOf(RegraNegocioException.class);
        assertThatThrownBy(() -> service.gerarEanInterno(-1)).isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void eanInvalidoENuncaCadastrado() {
        when(repository.findByCodigoEan(any())).thenReturn(Optional.empty());
        when(repository.findByProduto(any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.cadastrarOuAtualizar(produtoA, "0000000000000", "user"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("Código EAN-13 inválido");
    }

    @Test
    void eanJaUsadoPorOutroProdutoEBloqueado() {
        CodigoBarras existente = new CodigoBarras();
        existente.setProduto(produtoB);
        existente.setCodigoEan("4006381333931");
        when(repository.findByCodigoEan("4006381333931")).thenReturn(Optional.of(existente));

        assertThatThrownBy(() -> service.cadastrarOuAtualizar(produtoA, "4006381333931", "user"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("já utilizado pelo produto");
    }

    @Test
    void produtoJaTemOutroEanCadastradoEBloqueado() {
        when(repository.findByCodigoEan(any())).thenReturn(Optional.empty());
        CodigoBarras existente = new CodigoBarras();
        existente.setProduto(produtoA);
        existente.setCodigoEan("4006381333931");
        when(repository.findByProduto(produtoA)).thenReturn(Optional.of(existente));

        // EAN diferente, também válido: "4006381333931" com outro dígito verificador recalculado
        // não é trivial de forjar manualmente aqui — usamos o EAN interno gerado, que sempre
        // valida, garantindo que o teste exercite a checagem "produto já tem outro EAN".
        String outroEanValido = service.gerarEanInterno(99);

        assertThatThrownBy(() -> service.cadastrarOuAtualizar(produtoA, outroEanValido, "user"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("já cadastrado com outro código de barras");
    }

    @Test
    void cadastroNovoComSucesso() {
        when(repository.findByCodigoEan(any())).thenReturn(Optional.empty());
        when(repository.findByProduto(any())).thenReturn(Optional.empty());

        CodigoBarras resultado = service.cadastrarOuAtualizar(produtoA, "4006381333931", "user");

        assertThat(resultado.getCodigoEan()).isEqualTo("4006381333931");
        assertThat(resultado.getProduto()).isEqualTo(produtoA);
        assertThat(resultado.getUsuario()).isEqualTo("user");
        assertThat(resultado.getDataCadastro()).isNotNull();
    }
}
