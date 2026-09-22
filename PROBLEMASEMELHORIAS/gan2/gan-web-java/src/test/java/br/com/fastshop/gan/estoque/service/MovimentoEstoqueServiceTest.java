package br.com.fastshop.gan.estoque.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.cadastros.domain.Empresa;
import br.com.fastshop.gan.cadastros.domain.EmpresaId;
import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.estoque.domain.Estoque;
import br.com.fastshop.gan.estoque.domain.MovimentoEstoque;
import br.com.fastshop.gan.estoque.domain.Produto;
import br.com.fastshop.gan.estoque.domain.ProdutoId;
import br.com.fastshop.gan.estoque.domain.TipoMovimento;
import br.com.fastshop.gan.estoque.repository.EstoqueRepository;
import br.com.fastshop.gan.estoque.repository.MovimentoEstoqueRepository;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Valida especificamente o achado 🔴 da Fase 2 sobre {@code ATUAL_STOCK} assumir "saída"
 * silenciosamente quando o tipo de movimento vem vazio — ver
 * docs-claude/business-rules/03a-movimentacao-fisica-estoque.md. Esta reescrita nunca deve
 * assumir um tipo de movimento por default.
 */
class MovimentoEstoqueServiceTest {

    private EstoqueRepository estoqueRepository;
    private MovimentoEstoqueRepository movimentoRepository;
    private MovimentoEstoqueService service;
    private Estoque estoque;

    @BeforeEach
    void setUp() {
        estoqueRepository = mock(EstoqueRepository.class);
        movimentoRepository = mock(MovimentoEstoqueRepository.class);
        when(estoqueRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(movimentoRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service = new MovimentoEstoqueService(estoqueRepository, movimentoRepository, new CustoMedioService(), false);

        Empresa empresa = new Empresa();
        empresa.setId(new EmpresaId(1, "01"));
        Produto produto = new Produto();
        produto.setId(new ProdutoId("FS", "000000000001"));

        estoque = new Estoque();
        estoque.setId(1L);
        estoque.setEmpresa(empresa);
        estoque.setProduto(produto);
        estoque.setQuantidadeAtual(new BigDecimal("10"));
        estoque.setCustoMedio(new BigDecimal("5.00"));
    }

    @Test
    void tipoDeMovimentoNuloDeveSerRejeitadoSemAssumirDefault() {
        assertThatThrownBy(() -> service.aplicarMovimento(estoque, null, BigDecimal.TEN, null, "doc", "user"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("Tipo de movimento é obrigatório");

        // Confirma que NADA foi persistido/alterado — a rejeição é total, não um fallback parcial.
        assertThat(estoque.getQuantidadeAtual()).isEqualByComparingTo("10");
    }

    @Test
    void quantidadeZeroOuNegativaDeveSerRejeitada() {
        assertThatThrownBy(() -> service.aplicarMovimento(estoque, TipoMovimento.ENTRADA, BigDecimal.ZERO,
                BigDecimal.TEN, "doc", "user"))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void entradaIncrementaSaldoERecalculaCustoMedio() {
        MovimentoEstoque movimento = service.aplicarMovimento(
                estoque, TipoMovimento.ENTRADA, new BigDecimal("10"), new BigDecimal("7.00"), "NF123", "user");

        assertThat(estoque.getQuantidadeAtual()).isEqualByComparingTo("20");
        // (10*5 + 10*7) / 20 = 6.0000
        assertThat(estoque.getCustoMedio()).isEqualByComparingTo("6.0000");
        assertThat(movimento.getTipo()).isEqualTo(TipoMovimento.ENTRADA);
    }

    @Test
    void saidaDecrementaSaldoENaoAlteraCustoMedio() {
        service.aplicarMovimento(estoque, TipoMovimento.SAIDA, new BigDecimal("4"), null, "PED456", "user");

        assertThat(estoque.getQuantidadeAtual()).isEqualByComparingTo("6");
        assertThat(estoque.getCustoMedio()).isEqualByComparingTo("5.00");
    }

    @Test
    void saidaQueEstouraSaldoEBloqueadaPorPadrao() {
        assertThatThrownBy(() -> service.aplicarMovimento(
                estoque, TipoMovimento.SAIDA, new BigDecimal("999"), null, "PED789", "user"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("saldo negativo");
    }

    @Test
    void saidaEPermitidaQuandoSaldoNegativoHabilitadoExplicitamente() {
        MovimentoEstoqueService servicoPermissivo =
                new MovimentoEstoqueService(estoqueRepository, movimentoRepository, new CustoMedioService(), true);

        servicoPermissivo.aplicarMovimento(estoque, TipoMovimento.SAIDA, new BigDecimal("50"), null, "PED999", "user");

        assertThat(estoque.getQuantidadeAtual()).isEqualByComparingTo("-40");
    }

    @Test
    void entradaSemCustoUnitarioEBloqueada() {
        assertThatThrownBy(() -> service.aplicarMovimento(
                estoque, TipoMovimento.ENTRADA, new BigDecimal("5"), null, "NF1", "user"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("Custo unitário");
    }
}
