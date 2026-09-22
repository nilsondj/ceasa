package br.com.fastshop.gan.estoque.web;

import br.com.fastshop.gan.estoque.domain.Produto;
import br.com.fastshop.gan.estoque.domain.ProdutoId;
import br.com.fastshop.gan.estoque.service.ProdutoService;
import br.com.fastshop.gan.estoque.web.dto.ProdutoRequest;
import br.com.fastshop.gan.estoque.web.dto.ProdutoResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/produtos")
public class ProdutoController {

    private final ProdutoService produtoService;

    public ProdutoController(ProdutoService produtoService) {
        this.produtoService = produtoService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProdutoResponse cadastrar(@Valid @RequestBody ProdutoRequest request) {
        Produto produto = new Produto();
        produto.setId(new ProdutoId(request.fabricante(), request.codigo()));
        produto.setDescricao(request.descricao());
        return ProdutoResponse.de(produtoService.cadastrar(produto));
    }

    @GetMapping("/{fabricante}/{codigo}")
    public ProdutoResponse buscar(@PathVariable String fabricante, @PathVariable String codigo) {
        return ProdutoResponse.de(produtoService.buscar(fabricante, codigo));
    }
}
