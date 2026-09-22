package br.com.fastshop.gan.estoque.service;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.estoque.domain.Produto;
import br.com.fastshop.gan.estoque.domain.ProdutoId;
import br.com.fastshop.gan.estoque.repository.ProdutoRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Cadastro mínimo de produto — ver nota de escopo em {@link Produto}. */
@Service
public class ProdutoService {

    private final ProdutoRepository produtoRepository;

    public ProdutoService(ProdutoRepository produtoRepository) {
        this.produtoRepository = produtoRepository;
    }

    @Transactional
    public Produto cadastrar(Produto produto) {
        if (produtoRepository.existsById(produto.getId())) {
            throw new RegraNegocioException("Já existe produto cadastrado com o SKU " + produto.getId().getSku());
        }
        return produtoRepository.save(produto);
    }

    public Produto buscar(String fabricante, String codigo) {
        return produtoRepository.findById(new ProdutoId(fabricante, codigo))
                .orElseThrow(() -> new RegraNegocioException("Produto não encontrado: " + fabricante + codigo));
    }
}
