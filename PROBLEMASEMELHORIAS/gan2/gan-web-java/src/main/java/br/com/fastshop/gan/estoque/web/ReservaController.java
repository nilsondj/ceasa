package br.com.fastshop.gan.estoque.web;

import br.com.fastshop.gan.cadastros.domain.Empresa;
import br.com.fastshop.gan.cadastros.domain.EmpresaId;
import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.cadastros.repository.EmpresaRepository;
import br.com.fastshop.gan.estoque.domain.Estoque;
import br.com.fastshop.gan.estoque.domain.Produto;
import br.com.fastshop.gan.estoque.domain.ReservaEstoque;
import br.com.fastshop.gan.estoque.repository.ReservaEstoqueRepository;
import br.com.fastshop.gan.estoque.service.EstoqueService;
import br.com.fastshop.gan.estoque.service.ProdutoService;
import br.com.fastshop.gan.estoque.service.ReservaEstoqueService;
import br.com.fastshop.gan.estoque.web.dto.ReservaRequest;
import br.com.fastshop.gan.estoque.web.dto.ReservaResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/estoque/reservas")
public class ReservaController {

    private final ReservaEstoqueService reservaEstoqueService;
    private final ReservaEstoqueRepository reservaEstoqueRepository;
    private final EstoqueService estoqueService;
    private final EmpresaRepository empresaRepository;
    private final ProdutoService produtoService;

    public ReservaController(ReservaEstoqueService reservaEstoqueService,
                              ReservaEstoqueRepository reservaEstoqueRepository,
                              EstoqueService estoqueService, EmpresaRepository empresaRepository,
                              ProdutoService produtoService) {
        this.reservaEstoqueService = reservaEstoqueService;
        this.reservaEstoqueRepository = reservaEstoqueRepository;
        this.estoqueService = estoqueService;
        this.empresaRepository = empresaRepository;
        this.produtoService = produtoService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ReservaResponse reservar(@Valid @RequestBody ReservaRequest request) {
        Empresa empresa = empresaRepository.findById(new EmpresaId(request.empresaCodigo(), request.empresaFilial()))
                .orElseThrow(() -> new RegraNegocioException("Empresa/filial não encontrada"));
        Produto produto = produtoService.buscar(request.produtoFabricante(), request.produtoCodigo());
        Estoque estoque = estoqueService.buscarOuCriar(empresa, produto);

        return ReservaResponse.de(reservaEstoqueService.reservar(estoque, request.quantidade(), request.referenciaPedido()));
    }

    @PostMapping("/{id}/liberar")
    public ReservaResponse liberar(@PathVariable Long id) {
        ReservaEstoque reserva = reservaEstoqueRepository.findById(id)
                .orElseThrow(() -> new RegraNegocioException("Reserva não encontrada: " + id));
        reservaEstoqueService.liberar(reserva);
        return ReservaResponse.de(reserva);
    }
}
