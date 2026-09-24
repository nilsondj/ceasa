package br.com.fastshop.gan.listacasamento.service;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.listacasamento.domain.ItemListaCasamento;
import java.time.LocalDate;
import org.springframework.stereotype.Service;

/**
 * Efetivação da Autorização de Faturamento (AF) de um item — equivalente a {@code EfetivarAF()}
 * (`ganlib3.prg:547-1078`). Ver
 * docs-claude/business-rules/11a-lista-casamento-ciclo-vida.md, seção 5.2.
 *
 * <p><b>Fora de escopo desta versão</b>: a fila {@code LSTSTATUS} ({@code GravaStatusAF()}, geração
 * de evento para o site) e a exportação/impressão do documento de AF ({@code lstaf()}/{@code
 * lstaf2()}) — ver README.
 */
@Service
public class EfetivacaoAfService {

    /**
     * @throws RegraNegocioException se não houver disponibilidade de Entrega/Instala ou de pack —
     *         nesse último caso, produto fora de linha bloqueia definitivamente com mensagem
     *         específica
     */
    public void efetivar(ItemListaCasamento item, boolean disponibilidadeEntregaInstala,
                          boolean disponibilidadePack, boolean produtoForaDeLinha, Long numeroAf,
                          String origem, LocalDate dataEntrega) {
        if (!disponibilidadeEntregaInstala) {
            throw new RegraNegocioException("Af Cancelada por indisponibilidade de entrega/instala");
        }
        if (!disponibilidadePack) {
            if (produtoForaDeLinha) {
                throw new RegraNegocioException("Pedido com produto " + item.getCodigoProduto()
                        + " sem pack e fora de linha. Nao e permitida a autorizacao da entrega");
            }
            throw new RegraNegocioException("Af Cancelada por falta de pack");
        }
        item.setAf(numeroAf);
        // NAVULSO := .t. sempre, por todo caminho de efetivação — ver Javadoc de ItemListaCasamento.
        item.setAvulso(true);
        item.setAutorizacaoEfetivada(true);
    }

    /** {@code cOrigem="E"} — cancelamento da AF pelos próprios noivos, via site. */
    public void cancelarPelosNoivos(ItemListaCasamento item) {
        item.setAf(null);
        item.setAutorizacaoEfetivada(false);
    }
}
