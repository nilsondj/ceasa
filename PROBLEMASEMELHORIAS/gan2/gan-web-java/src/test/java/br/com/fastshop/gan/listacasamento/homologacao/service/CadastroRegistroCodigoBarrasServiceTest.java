package br.com.fastshop.gan.listacasamento.homologacao.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.catalogo.service.CodigoBarrasService;
import br.com.fastshop.gan.listacasamento.homologacao.domain.RegistroCodigoBarras;
import br.com.fastshop.gan.listacasamento.homologacao.repository.RegistroCodigoBarrasRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Valida {@code cadcodbar()}: bloqueio MDM, unicidade tripla e precedência de CODBARFS sobre CODBAR. */
class CadastroRegistroCodigoBarrasServiceTest {

    private RegistroCodigoBarrasRepository repository;
    private CadastroRegistroCodigoBarrasService service;

    @BeforeEach
    void setUp() {
        repository = mock(RegistroCodigoBarrasRepository.class);
        CodigoBarrasService codigoBarrasService = new CodigoBarrasService(mock(br.com.fastshop.gan.catalogo.repository.CodigoBarrasRepository.class));
        service = new CadastroRegistroCodigoBarrasService(repository, codigoBarrasService);
        when(repository.findByCodigoProduto(any())).thenReturn(Optional.empty());
        when(repository.findByCodigoBarraComercial(any())).thenReturn(Optional.empty());
        when(repository.findByCodigoBarraFastShop(any())).thenReturn(Optional.empty());
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private RegistroCodigoBarras registro() {
        RegistroCodigoBarras r = new RegistroCodigoBarras();
        r.setCodigoProduto("PROD1");
        r.setCodigoBarraComercial("111");
        return r;
    }

    @Test
    void mdmAtivoBloqueiaCadastro() {
        assertThatThrownBy(() -> service.cadastrar(registro(), true))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("MDM ATIVO");
    }

    @Test
    void produtoJaCadastradoEmOutroRegistroLancaExcecao() {
        RegistroCodigoBarras existente = registro();
        existente.setId(99L);
        when(repository.findByCodigoProduto("PROD1")).thenReturn(Optional.of(existente));

        assertThatThrownBy(() -> service.cadastrar(registro(), false))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("Produto ja cadastrado");
    }

    @Test
    void codigoBarraJaUtilizadoEmOutroProdutoLancaExcecao() {
        RegistroCodigoBarras existente = registro();
        existente.setId(99L);
        when(repository.findByCodigoBarraComercial("111")).thenReturn(Optional.of(existente));

        assertThatThrownBy(() -> service.cadastrar(registro(), false))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("Codigo de Barras ja utilizado");
    }

    @Test
    void codigoBarraFastShopDivergenteSobrescreveCodigoComercial() {
        RegistroCodigoBarras novo = registro();
        novo.setCodigoBarraFastShop("78999999" + "00019");

        RegistroCodigoBarras salvo = service.cadastrar(novo, false);

        assertThat(salvo.getCodigoBarraComercial()).isEqualTo(novo.getCodigoBarraFastShop());
    }

    @Test
    void cadastroValidoSemConflitosEGravado() {
        RegistroCodigoBarras salvo = service.cadastrar(registro(), false);

        assertThat(salvo.getCodigoProduto()).isEqualTo("PROD1");
    }

    @Test
    void registroValidadoNaoPodeSerEditado() {
        RegistroCodigoBarras registro = registro();
        registro.setValidado(true);

        assertThatThrownBy(() -> service.verificarEditavel(registro)).isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void gerarEanFastShopReaproveitaAlgoritmoCorretoDoCatalogo() {
        String ean = service.gerarEanFastShop(1);

        assertThat(ean).hasSize(13);
        assertThat(ean).startsWith("78999999");
    }
}
