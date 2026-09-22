package br.com.fastshop.gan.estoque.web;

import br.com.fastshop.gan.cadastros.domain.Empresa;
import br.com.fastshop.gan.cadastros.domain.EmpresaId;
import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.cadastros.repository.EmpresaRepository;
import br.com.fastshop.gan.estoque.domain.Estoque;
import br.com.fastshop.gan.estoque.domain.Produto;
import br.com.fastshop.gan.estoque.service.ConciliacaoEstoqueService;
import br.com.fastshop.gan.estoque.service.EstoqueService;
import br.com.fastshop.gan.estoque.service.MovimentoEstoqueService;
import br.com.fastshop.gan.estoque.service.ProdutoService;
import br.com.fastshop.gan.estoque.web.dto.EstoqueResponse;
import br.com.fastshop.gan.estoque.web.dto.MovimentoRequest;
import br.com.fastshop.gan.estoque.web.dto.MovimentoResponse;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Consulta de saldo e registro de movimento — equivalente às telas que chamavam
 * {@code ATUAL_STOCK()} no legado. Ver docs-claude/business-rules/03a-movimentacao-fisica-estoque.md.
 */
@RestController
@RequestMapping("/api/estoque")
public class EstoqueController {

    private final EstoqueService estoqueService;
    private final EmpresaRepository empresaRepository;
    private final ProdutoService produtoService;
    private final MovimentoEstoqueService movimentoEstoqueService;
    private final ConciliacaoEstoqueService conciliacaoEstoqueService;

    public EstoqueController(EstoqueService estoqueService, EmpresaRepository empresaRepository,
                              ProdutoService produtoService, MovimentoEstoqueService movimentoEstoqueService,
                              ConciliacaoEstoqueService conciliacaoEstoqueService) {
        this.estoqueService = estoqueService;
        this.empresaRepository = empresaRepository;
        this.produtoService = produtoService;
        this.movimentoEstoqueService = movimentoEstoqueService;
        this.conciliacaoEstoqueService = conciliacaoEstoqueService;
    }

    @GetMapping("/{empresaCodigo}/{empresaFilial}/{produtoFabricante}/{produtoCodigo}")
    public EstoqueResponse consultarSaldo(@PathVariable Integer empresaCodigo, @PathVariable String empresaFilial,
                                           @PathVariable String produtoFabricante, @PathVariable String produtoCodigo) {
        return EstoqueResponse.de(estoqueService.buscar(empresaCodigo, empresaFilial, produtoFabricante, produtoCodigo));
    }

    @PostMapping("/movimentos")
    public MovimentoResponse registrarMovimento(@Valid @RequestBody MovimentoRequest request,
                                                 Authentication authentication) {
        Empresa empresa = buscarEmpresa(request.empresaCodigo(), request.empresaFilial());
        Produto produto = produtoService.buscar(request.produtoFabricante(), request.produtoCodigo());
        Estoque estoque = estoqueService.buscarOuCriar(empresa, produto);

        String usuario = authentication != null ? authentication.getName() : "desconhecido";
        return MovimentoResponse.de(movimentoEstoqueService.aplicarMovimento(
                estoque, request.tipo(), request.quantidade(), request.custoUnitario(),
                request.documentoReferencia(), usuario));
    }

    @GetMapping("/{empresaCodigo}/{empresaFilial}/{produtoFabricante}/{produtoCodigo}/conciliacao")
    public ConciliacaoEstoqueService.RelatorioConciliacao conciliar(
            @PathVariable Integer empresaCodigo, @PathVariable String empresaFilial,
            @PathVariable String produtoFabricante, @PathVariable String produtoCodigo) {
        Estoque estoque = estoqueService.buscar(empresaCodigo, empresaFilial, produtoFabricante, produtoCodigo);
        return conciliacaoEstoqueService.conciliar(estoque);
    }

    private Empresa buscarEmpresa(Integer codigo, String filial) {
        return empresaRepository.findById(new EmpresaId(codigo, filial))
                .orElseThrow(() -> new RegraNegocioException("Empresa/filial não encontrada: " + codigo + "/" + filial));
    }
}
