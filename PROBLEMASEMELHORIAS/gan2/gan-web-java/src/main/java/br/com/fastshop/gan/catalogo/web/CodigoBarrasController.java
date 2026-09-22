package br.com.fastshop.gan.catalogo.web;

import br.com.fastshop.gan.catalogo.service.CodigoBarrasService;
import br.com.fastshop.gan.catalogo.web.dto.CodigoBarrasRequest;
import br.com.fastshop.gan.catalogo.web.dto.CodigoBarrasResponse;
import br.com.fastshop.gan.estoque.domain.Produto;
import br.com.fastshop.gan.estoque.service.ProdutoService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Cadastro de código de barras (EAN) — equivalente a {@code cadcodbar()} (`ganlib2.prg:8002`).
 * Ver docs-claude/business-rules/06a-cadastro-produto-mat.md.
 */
@RestController
@RequestMapping("/api/catalogo/codigos-barras")
public class CodigoBarrasController {

    private final CodigoBarrasService codigoBarrasService;
    private final ProdutoService produtoService;

    public CodigoBarrasController(CodigoBarrasService codigoBarrasService, ProdutoService produtoService) {
        this.codigoBarrasService = codigoBarrasService;
        this.produtoService = produtoService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CodigoBarrasResponse cadastrarOuAtualizar(@Valid @RequestBody CodigoBarrasRequest request,
                                                       Authentication authentication) {
        Produto produto = produtoService.buscar(request.produtoFabricante(), request.produtoCodigo());
        String usuario = authentication != null ? authentication.getName() : "desconhecido";
        return CodigoBarrasResponse.de(
                codigoBarrasService.cadastrarOuAtualizar(produto, request.codigoEan(), usuario));
    }
}
