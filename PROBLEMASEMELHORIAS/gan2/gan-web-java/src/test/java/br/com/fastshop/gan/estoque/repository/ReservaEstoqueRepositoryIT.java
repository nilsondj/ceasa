package br.com.fastshop.gan.estoque.repository;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.cadastros.GanCadastrosApplication;
import br.com.fastshop.gan.cadastros.domain.Empresa;
import br.com.fastshop.gan.cadastros.domain.EmpresaId;
import br.com.fastshop.gan.cadastros.repository.EmpresaRepository;
import br.com.fastshop.gan.estoque.domain.Estoque;
import br.com.fastshop.gan.estoque.domain.Produto;
import br.com.fastshop.gan.estoque.domain.ProdutoId;
import br.com.fastshop.gan.estoque.domain.ReservaEstoque;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * Valida as duas queries de {@link ReservaEstoqueRepository} usadas por caminhos com semântica de
 * expiração opostas: {@code buscarExpiradasNaoLiberadas} (expiração por tempo, módulo Estoque) e
 * {@code findByReferenciaPedidoStartingWithAndLiberadaFalse} (reserva técnica de PDC, que nunca
 * expira por tempo — ver Javadoc do repositório e {@code ReservaTecnicaDevolucaoCompraService}).
 */
@SpringBootTest(classes = GanCadastrosApplication.class)
@Transactional
class ReservaEstoqueRepositoryIT {

    @Autowired
    private ReservaEstoqueRepository reservaEstoqueRepository;

    @Autowired
    private EstoqueRepository estoqueRepository;

    @Autowired
    private EmpresaRepository empresaRepository;

    @Autowired
    private ProdutoRepository produtoRepository;

    private Estoque criarEstoque(String sufixoProduto) {
        Empresa empresa = empresaRepository.findById(new EmpresaId(3, "30")).orElseGet(() -> {
            Empresa nova = new Empresa();
            nova.setId(new EmpresaId(3, "30"));
            nova.setNome("Filial para teste de reserva");
            return empresaRepository.saveAndFlush(nova);
        });

        Produto produto = new Produto();
        produto.setId(new ProdutoId("96", sufixoProduto));
        produto.setDescricao("Produto para teste de reserva " + sufixoProduto);
        produtoRepository.saveAndFlush(produto);

        Estoque estoque = new Estoque();
        estoque.setEmpresa(empresa);
        estoque.setProduto(produto);
        estoque.setQuantidadeAtual(new BigDecimal("5.000"));
        return estoqueRepository.saveAndFlush(estoque);
    }

    private ReservaEstoque criarReserva(Estoque estoque, String referenciaPedido, LocalDateTime dataExpiracao,
                                         boolean liberada) {
        ReservaEstoque reserva = new ReservaEstoque();
        reserva.setEstoque(estoque);
        reserva.setQuantidade(new BigDecimal("1.000"));
        reserva.setReferenciaPedido(referenciaPedido);
        reserva.setDataCriacao(LocalDateTime.now());
        reserva.setDataExpiracao(dataExpiracao);
        reserva.setLiberada(liberada);
        return reservaEstoqueRepository.saveAndFlush(reserva);
    }

    @Test
    void buscarExpiradasNaoLiberadasIgnoraJaLiberadasEAindaNaoVencidas() {
        Estoque estoque = criarEstoque("000000000010");
        LocalDateTime agora = LocalDateTime.of(2026, 6, 1, 12, 0);

        criarReserva(estoque, "PED0001", agora.minusHours(1), false);
        criarReserva(estoque, "PED0002", agora.minusHours(1), true);
        criarReserva(estoque, "PED0003", agora.plusHours(1), false);

        assertThat(reservaEstoqueRepository.buscarExpiradasNaoLiberadas(agora))
                .extracting(ReservaEstoque::getReferenciaPedido)
                .containsExactly("PED0001");
    }

    @Test
    void findByReferenciaPedidoStartingWithLocalizaReservaTecnicaDePdcSemLevarEmContaExpiracao() {
        Estoque estoque = criarEstoque("000000000011");
        LocalDateTime jaVencida = LocalDateTime.of(2020, 1, 1, 0, 0);

        criarReserva(estoque, "PDC_555", jaVencida, false);
        criarReserva(estoque, "PED0004", jaVencida, false);

        assertThat(reservaEstoqueRepository.findByReferenciaPedidoStartingWithAndLiberadaFalse("PDC_"))
                .extracting(ReservaEstoque::getReferenciaPedido)
                .containsExactly("PDC_555");
    }
}
