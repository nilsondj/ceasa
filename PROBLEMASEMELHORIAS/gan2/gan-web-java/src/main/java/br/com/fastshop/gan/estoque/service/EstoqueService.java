package br.com.fastshop.gan.estoque.service;

import br.com.fastshop.gan.cadastros.domain.Empresa;
import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.estoque.domain.Estoque;
import br.com.fastshop.gan.estoque.domain.Produto;
import br.com.fastshop.gan.estoque.repository.EstoqueRepository;
import java.math.BigDecimal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EstoqueService {

    private final EstoqueRepository estoqueRepository;

    public EstoqueService(EstoqueRepository estoqueRepository) {
        this.estoqueRepository = estoqueRepository;
    }

    public Estoque buscar(Integer empresaCodigo, String empresaFilial, String produtoFabricante, String produtoCodigo) {
        return estoqueRepository.buscar(empresaCodigo, empresaFilial, produtoFabricante, produtoCodigo)
                .orElseThrow(() -> new RegraNegocioException(
                        "Não há saldo cadastrado para este produto nesta filial"));
    }

    /** Retorna o saldo existente ou cria uma linha zerada — equivalente ao comportamento do
     *  legado de criar {@code ESTOQ} sob demanda na primeira movimentação de um produto novo
     *  numa filial. */
    @Transactional
    public Estoque buscarOuCriar(Empresa empresa, Produto produto) {
        return estoqueRepository
                .buscar(empresa.getId().getCodigo(), empresa.getId().getFilial(),
                        produto.getId().getFabricante(), produto.getId().getCodigo())
                .orElseGet(() -> {
                    Estoque novo = new Estoque();
                    novo.setEmpresa(empresa);
                    novo.setProduto(produto);
                    novo.setQuantidadeInicial(BigDecimal.ZERO);
                    novo.setQuantidadeAtual(BigDecimal.ZERO);
                    novo.setQuantidadeReservada(BigDecimal.ZERO);
                    novo.setCustoMedio(BigDecimal.ZERO);
                    return estoqueRepository.save(novo);
                });
    }
}
