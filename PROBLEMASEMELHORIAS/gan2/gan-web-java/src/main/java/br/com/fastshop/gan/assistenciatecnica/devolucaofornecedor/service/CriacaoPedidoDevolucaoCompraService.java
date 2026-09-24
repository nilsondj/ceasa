package br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.service;

import br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.domain.ContextoFiscalDevolucaoCompra;
import br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.domain.ItemPedidoDevolucaoCompra;
import br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.domain.PedidoDevolucaoCompra;
import br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.repository.ItemPedidoDevolucaoCompraRepository;
import br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.repository.PedidoDevolucaoCompraRepository;
import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Criação do cabeçalho e itens de um pedido de Devolução de Compra ao Fornecedor — equivalente ao
 * ramo {@code lPed_dev_compra} de {@code emiss_nfcompl()} (`emiss_nfcompl.prg:3284-3384,
 * 1998-2038`). Ver docs-claude/business-rules/10a-assistencia-tecnica-devolucao-fornecedor.md,
 * seção 9.1.
 *
 * <p>Os valores fiscais em {@link ContextoFiscalDevolucaoCompra} e os custos/tributação de cada
 * {@link ItemPedidoDevolucaoCompra} são recebidos já resolvidos — este serviço só monta e persiste
 * a estrutura de dados, sem calcular nada fiscal (ver decisão de design em
 * {@link PedidoDevolucaoCompra}).
 */
@Service
public class CriacaoPedidoDevolucaoCompraService {

    private final PedidoDevolucaoCompraRepository pedidoRepository;
    private final ItemPedidoDevolucaoCompraRepository itemRepository;

    public CriacaoPedidoDevolucaoCompraService(PedidoDevolucaoCompraRepository pedidoRepository,
                                                ItemPedidoDevolucaoCompraRepository itemRepository) {
        this.pedidoRepository = pedidoRepository;
        this.itemRepository = itemRepository;
    }

    @Transactional
    public PedidoDevolucaoCompra criar(Integer empresa, String filial, String fornecedor,
                                        String chaveDocumentoEstoque, ContextoFiscalDevolucaoCompra fiscal,
                                        List<ItemPedidoDevolucaoCompra> itens) {
        if (itens == null || itens.isEmpty()) {
            throw new RegraNegocioException("Pedido de devolucao de compra precisa de ao menos um item");
        }

        PedidoDevolucaoCompra pedido = new PedidoDevolucaoCompra();
        pedido.setEmpresa(empresa);
        pedido.setFilial(filial);
        pedido.setFornecedor(fornecedor);
        pedido.setChaveDocumentoEstoque(chaveDocumentoEstoque);
        pedido.setValorIcms(fiscal.valorIcms());
        pedido.setValorIcmsSt(fiscal.valorIcmsSt());
        pedido.setValorIpi(fiscal.valorIpi());
        pedido.setValorPis(fiscal.valorPis());
        pedido.setValorCofins(fiscal.valorCofins());
        pedido.setValorFrete(fiscal.valorFrete());
        pedido.setValorEncargoCompra(fiscal.valorEncargoCompra());
        pedido.setDataCriacao(LocalDateTime.now());
        pedidoRepository.save(pedido);

        for (ItemPedidoDevolucaoCompra item : itens) {
            item.setPedido(pedido);
            itemRepository.save(item);
        }
        return pedido;
    }
}
