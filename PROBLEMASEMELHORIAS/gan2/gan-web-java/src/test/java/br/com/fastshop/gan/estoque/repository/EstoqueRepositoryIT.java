package br.com.fastshop.gan.estoque.repository;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.fastshop.gan.cadastros.GanCadastrosApplication;
import br.com.fastshop.gan.cadastros.domain.Empresa;
import br.com.fastshop.gan.cadastros.domain.EmpresaId;
import br.com.fastshop.gan.cadastros.repository.EmpresaRepository;
import br.com.fastshop.gan.estoque.domain.Estoque;
import br.com.fastshop.gan.estoque.domain.Produto;
import br.com.fastshop.gan.estoque.domain.ProdutoId;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/**
 * Valida {@link EstoqueRepository#buscar} — a chave composta empresa+produto é montada via join
 * de duas {@code @ManyToOne}/{@code @JoinColumns} em cascata (não uma coluna simples), então só um
 * teste que grava e relê de verdade pega um JPQL malformado ou uma coluna de join trocada.
 */
@SpringBootTest(classes = GanCadastrosApplication.class)
@Transactional
class EstoqueRepositoryIT {

    @Autowired
    private EstoqueRepository estoqueRepository;

    @Autowired
    private EmpresaRepository empresaRepository;

    @Autowired
    private ProdutoRepository produtoRepository;

    @Test
    void buscarEncontraPelaChaveCompostaEmpresaEProduto() {
        Empresa empresa = new Empresa();
        empresa.setId(new EmpresaId(2, "20"));
        empresa.setNome("Filial para teste de estoque");
        empresaRepository.saveAndFlush(empresa);

        Produto produto = new Produto();
        produto.setId(new ProdutoId("97", "000000000003"));
        produto.setDescricao("Produto para teste de estoque");
        produtoRepository.saveAndFlush(produto);

        Estoque estoque = new Estoque();
        estoque.setEmpresa(empresa);
        estoque.setProduto(produto);
        estoque.setQuantidadeAtual(new BigDecimal("10.000"));
        estoqueRepository.saveAndFlush(estoque);

        assertThat(estoqueRepository.buscar(2, "20", "97", "000000000003")).isPresent();
        assertThat(estoqueRepository.buscar(2, "20", "97", "000000000099")).isEmpty();
        assertThat(estoqueRepository.buscar(9, "99", "97", "000000000003")).isEmpty();
    }
}
