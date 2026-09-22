package br.com.fastshop.gan.catalogo.web;

import br.com.fastshop.gan.catalogo.domain.SolicitacaoCadastroProduto;
import br.com.fastshop.gan.catalogo.domain.ViolacaoCadastro;
import br.com.fastshop.gan.catalogo.service.CadastroProdutoValidator;
import java.util.List;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Validação de payload de cadastro de produto — equivalente a {@code MDM_valida_CadProd()}
 * (`libintegra.prg:11488`). Ver docs-claude/business-rules/06a-cadastro-produto-mat.md.
 */
@RestController
@RequestMapping("/api/catalogo/validacao-cadastro")
public class CadastroProdutoValidacaoController {

    private final CadastroProdutoValidator validator;

    public CadastroProdutoValidacaoController(CadastroProdutoValidator validator) {
        this.validator = validator;
    }

    @PostMapping
    public List<ViolacaoCadastro> validar(@RequestBody SolicitacaoCadastroProduto solicitacao) {
        return validator.validar(solicitacao);
    }
}
