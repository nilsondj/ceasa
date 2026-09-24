package br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.web;

import br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.domain.ContextoFiscalDevolucaoCompra;
import br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.domain.ItemPedidoDevolucaoCompra;
import br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.domain.PedidoDevolucaoCompra;
import br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.domain.VinculoFichaPedidoDevolucao;
import br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.repository.PedidoDevolucaoCompraRepository;
import br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.repository.VinculoFichaPedidoDevolucaoRepository;
import br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.service.CriacaoPedidoDevolucaoCompraService;
import br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.service.FechamentoPedidoDevolucaoCompraService;
import br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.web.dto.CriarPedidoDevolucaoCompraRequest;
import br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.web.dto.FecharPedidoDevolucaoCompraRequest;
import br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.web.dto.ItemDevolucaoCompraRequest;
import br.com.fastshop.gan.assistenciatecnica.domain.EventoFicha;
import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Devolução de Compra ao Fornecedor (`PDEVCOMP`) — equivalente ao ramo `lPed_dev_compra` de `emiss_nfcompl()`. */
@RestController
@RequestMapping("/api/assistencia-tecnica/devolucao-fornecedor/pedidos")
public class PedidoDevolucaoCompraController {

    private final CriacaoPedidoDevolucaoCompraService criacaoService;
    private final FechamentoPedidoDevolucaoCompraService fechamentoService;
    private final PedidoDevolucaoCompraRepository pedidoRepository;
    private final VinculoFichaPedidoDevolucaoRepository vinculoRepository;

    public PedidoDevolucaoCompraController(CriacaoPedidoDevolucaoCompraService criacaoService,
                                            FechamentoPedidoDevolucaoCompraService fechamentoService,
                                            PedidoDevolucaoCompraRepository pedidoRepository,
                                            VinculoFichaPedidoDevolucaoRepository vinculoRepository) {
        this.criacaoService = criacaoService;
        this.fechamentoService = fechamentoService;
        this.pedidoRepository = pedidoRepository;
        this.vinculoRepository = vinculoRepository;
    }

    @PostMapping
    public PedidoDevolucaoCompra criar(@Valid @RequestBody CriarPedidoDevolucaoCompraRequest request) {
        ContextoFiscalDevolucaoCompra fiscal = new ContextoFiscalDevolucaoCompra(request.valorIcms(),
                request.valorIcmsSt(), request.valorIpi(), request.valorPis(), request.valorCofins(),
                request.valorFrete(), request.valorEncargoCompra());
        List<ItemPedidoDevolucaoCompra> itens = request.itens().stream().map(this::paraItem).toList();
        return criacaoService.criar(request.empresa(), request.filial(), request.fornecedor(),
                request.chaveDocumentoEstoque(), fiscal, itens);
    }

    @PostMapping("/{id}/fichas/{fichaTecnicaId}")
    public VinculoFichaPedidoDevolucao vincularFicha(@PathVariable Long id, @PathVariable Long fichaTecnicaId) {
        buscarOuFalhar(id);
        return vinculoRepository.save(new VinculoFichaPedidoDevolucao(id, fichaTecnicaId));
    }

    @PostMapping("/{id}/fechar")
    public PedidoDevolucaoCompra fechar(@PathVariable Long id, @Valid @RequestBody FecharPedidoDevolucaoCompraRequest request) {
        PedidoDevolucaoCompra pedido = buscarOuFalhar(id);
        EventoFicha evento = EventoFicha.porCodigoLegado(request.codigoEvento());
        fechamentoService.fechar(pedido, request.numeroNotaFiscal(), request.serieNotaFiscal(),
                request.tipoDocumento(), evento, request.usuario());
        return pedidoRepository.save(pedido);
    }

    private ItemPedidoDevolucaoCompra paraItem(ItemDevolucaoCompraRequest request) {
        ItemPedidoDevolucaoCompra item = new ItemPedidoDevolucaoCompra();
        item.setCodigoProduto(request.codigoProduto());
        item.setQuantidade(request.quantidade());
        item.setCustoReposicaoSimples(request.custoReposicaoSimples());
        item.setCustoReposicaoJuridico(request.custoReposicaoJuridico());
        item.setCustoReposicaoAvp(request.custoReposicaoAvp());
        item.setRateioFrete(request.rateioFrete());
        item.setBonus(request.bonus());
        item.setCodigoSituacaoTributaria(request.codigoSituacaoTributaria());
        return item;
    }

    private PedidoDevolucaoCompra buscarOuFalhar(Long id) {
        return pedidoRepository.findById(id)
                .orElseThrow(() -> new RegraNegocioException("Pedido de devolucao de compra nao encontrado: " + id));
    }
}
