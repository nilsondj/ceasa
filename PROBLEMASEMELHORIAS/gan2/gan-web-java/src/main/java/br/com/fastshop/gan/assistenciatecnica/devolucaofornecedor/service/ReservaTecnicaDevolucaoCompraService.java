package br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.service;

import br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.domain.PedidoDevolucaoCompra;
import br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.repository.PedidoDevolucaoCompraRepository;
import br.com.fastshop.gan.estoque.domain.Estoque;
import br.com.fastshop.gan.estoque.domain.ReservaEstoque;
import br.com.fastshop.gan.estoque.repository.ReservaEstoqueRepository;
import br.com.fastshop.gan.estoque.service.ReservaEstoqueService;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reserva técnica de estoque associada a um pedido de devolução de compra pendente — equivalente
 * à exceção {@code "PDC_" + chave do pedido} de `res_tecn.prg:433-444,549-560`. Ver
 * docs-claude/business-rules/10a-assistencia-tecnica-devolucao-fornecedor.md, seção 9.2.
 *
 * <p><b>Correção estrutural em relação à simplificação já documentada em {@code ReservaEstoque}</b>:
 * o motor genérico de reservas ({@code ReservaEstoqueService}) já substitui as ~10 regras de
 * expiração do legado por uma única política configurável por tempo — mas essa política genérica
 * nunca deveria se aplicar à reserva técnica de um PDC, que no legado **nunca** expira por tempo,
 * só é liberada quando o {@code PDEVCOMP} correspondente deixa de existir. Este serviço nunca
 * chama {@code ReservaEstoqueService#liberarExpiradas()} para essas reservas — um job que rode
 * ambas as rotinas deve excluir o prefixo {@code "PDC_"} da liberação por expiração genérica e
 * usar {@link #liberarSemPedidoCorrespondente} no lugar.
 */
@Service
public class ReservaTecnicaDevolucaoCompraService {

    private static final String PREFIXO_SESSAO = "PDC_";

    private final ReservaEstoqueService reservaEstoqueService;
    private final ReservaEstoqueRepository reservaEstoqueRepository;
    private final PedidoDevolucaoCompraRepository pedidoRepository;

    public ReservaTecnicaDevolucaoCompraService(ReservaEstoqueService reservaEstoqueService,
                                                 ReservaEstoqueRepository reservaEstoqueRepository,
                                                 PedidoDevolucaoCompraRepository pedidoRepository) {
        this.reservaEstoqueService = reservaEstoqueService;
        this.reservaEstoqueRepository = reservaEstoqueRepository;
        this.pedidoRepository = pedidoRepository;
    }

    @Transactional
    public ReservaEstoque reservar(Estoque estoque, BigDecimal quantidade, PedidoDevolucaoCompra pedido) {
        return reservaEstoqueService.reservar(estoque, quantidade, PREFIXO_SESSAO + pedido.getId());
    }

    /**
     * Libera todas as reservas técnicas ({@code "PDC_"} prefixo) cujo {@link PedidoDevolucaoCompra}
     * correspondente não existe mais (cancelado/apagado) — nunca por expiração de tempo.
     *
     * @return quantidade de reservas liberadas
     */
    @Transactional
    public int liberarSemPedidoCorrespondente() {
        List<ReservaEstoque> tecnicas = reservaEstoqueRepository
                .findByReferenciaPedidoStartingWithAndLiberadaFalse(PREFIXO_SESSAO);
        int liberadas = 0;
        for (ReservaEstoque reserva : tecnicas) {
            Long idPedido = extrairIdPedido(reserva.getReferenciaPedido());
            if (idPedido == null || pedidoRepository.existsById(idPedido)) {
                continue;
            }
            reservaEstoqueService.liberar(reserva);
            liberadas++;
        }
        return liberadas;
    }

    private Long extrairIdPedido(String referenciaPedido) {
        try {
            return Long.valueOf(referenciaPedido.substring(PREFIXO_SESSAO.length()));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
