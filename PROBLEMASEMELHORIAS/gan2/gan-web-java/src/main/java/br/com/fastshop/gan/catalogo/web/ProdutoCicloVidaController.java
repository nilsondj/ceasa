package br.com.fastshop.gan.catalogo.web;

import br.com.fastshop.gan.catalogo.service.CicloVidaProdutoService;
import br.com.fastshop.gan.catalogo.web.dto.BloqueioPedidoAntecipadoRequest;
import br.com.fastshop.gan.catalogo.web.dto.ForaDeLinhaRequest;
import br.com.fastshop.gan.catalogo.web.dto.ProdutoCicloVidaResponse;
import br.com.fastshop.gan.estoque.domain.Produto;
import br.com.fastshop.gan.estoque.service.ProdutoService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Fora de linha, reativação de substituído e bloqueio de pedido antecipado — equivalente às
 * telas {@code CUST2_10} e {@code alt_old.prg}. Ver
 * docs-claude/business-rules/06a-cadastro-produto-mat.md.
 */
@RestController
@RequestMapping("/api/catalogo/produtos/{fabricante}/{codigo}")
public class ProdutoCicloVidaController {

    private final CicloVidaProdutoService cicloVidaProdutoService;
    private final ProdutoService produtoService;

    public ProdutoCicloVidaController(CicloVidaProdutoService cicloVidaProdutoService, ProdutoService produtoService) {
        this.cicloVidaProdutoService = cicloVidaProdutoService;
        this.produtoService = produtoService;
    }

    @PostMapping("/fora-de-linha")
    public ProdutoCicloVidaResponse marcarForaDeLinha(@PathVariable String fabricante, @PathVariable String codigo,
                                                        @RequestBody(required = false) ForaDeLinhaRequest request) {
        Produto produto = produtoService.buscar(fabricante, codigo);
        String substituto = request != null ? request.skuProdutoSubstituto() : null;
        return ProdutoCicloVidaResponse.de(cicloVidaProdutoService.marcarForaDeLinha(produto, substituto));
    }

    @PostMapping("/fora-de-linha/reverter")
    public ProdutoCicloVidaResponse reverterForaDeLinha(@PathVariable String fabricante, @PathVariable String codigo) {
        Produto produto = produtoService.buscar(fabricante, codigo);
        return ProdutoCicloVidaResponse.de(cicloVidaProdutoService.reverterForaDeLinha(produto));
    }

    @PostMapping("/reativar-substituido")
    public ProdutoCicloVidaResponse reativarSubstituido(@PathVariable String fabricante, @PathVariable String codigo) {
        Produto produto = produtoService.buscar(fabricante, codigo);
        return ProdutoCicloVidaResponse.de(cicloVidaProdutoService.reativarSubstituido(produto));
    }

    @PostMapping("/bloqueio-pedido-antecipado")
    public ProdutoCicloVidaResponse atualizarBloqueioPedidoAntecipado(
            @PathVariable String fabricante, @PathVariable String codigo,
            @Valid @RequestBody BloqueioPedidoAntecipadoRequest request) {
        Produto produto = produtoService.buscar(fabricante, codigo);
        return ProdutoCicloVidaResponse.de(cicloVidaProdutoService.atualizarBloqueioPedidoAntecipado(
                produto, request.statusDisponibilidadeFornecedor()));
    }
}
