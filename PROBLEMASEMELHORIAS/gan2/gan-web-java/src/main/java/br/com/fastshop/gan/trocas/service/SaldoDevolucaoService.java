package br.com.fastshop.gan.trocas.service;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.trocas.domain.DevolucaoParcial;
import br.com.fastshop.gan.trocas.domain.Troca;
import br.com.fastshop.gan.trocas.repository.DevolucaoParcialRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Equivalente a {@code verif_s2()} (`trocas.prg:395-439`) na parte de controle de saldo —
 * impede devolver/trocar mais do que o que ainda resta de um item de uma NF de venda, dado o
 * que já foi devolvido anteriormente. Ver
 * docs-claude/data-model/03-trocas-devolucoes-garantias.md#frsdv.
 */
@Service
public class SaldoDevolucaoService {

    private final DevolucaoParcialRepository repository;

    public SaldoDevolucaoService(DevolucaoParcialRepository repository) {
        this.repository = repository;
    }

    /** Quantidade ainda disponível para devolução de um produto de uma NF de venda. */
    public BigDecimal saldoDisponivel(String nfNumero, String nfSerie, String nfFilial,
                                       String codigoProduto, BigDecimal quantidadeOriginalNf) {
        BigDecimal jaDevolvido = repository.somaDevolvido(nfNumero, nfSerie, nfFilial, codigoProduto);
        return quantidadeOriginalNf.subtract(jaDevolvido);
    }

    /**
     * @throws RegraNegocioException se não houver saldo, ou se a quantidade solicitada exceder
     *         o saldo disponível — mensagens equivalentes a `trocas.prg:20684` ("Esta nota
     *         fiscal ja foi devolvida integralmente !").
     */
    public void validarQuantidadeDisponivel(String nfNumero, String nfSerie, String nfFilial, String codigoProduto,
                                             BigDecimal quantidadeSolicitada, BigDecimal quantidadeOriginalNf) {
        BigDecimal saldo = saldoDisponivel(nfNumero, nfSerie, nfFilial, codigoProduto, quantidadeOriginalNf);
        if (saldo.compareTo(BigDecimal.ZERO) <= 0) {
            throw new RegraNegocioException(
                    "Esta nota fiscal já foi devolvida integralmente para o produto " + codigoProduto);
        }
        if (quantidadeSolicitada.compareTo(saldo) > 0) {
            throw new RegraNegocioException("Quantidade solicitada (" + quantidadeSolicitada
                    + ") excede o saldo disponível para devolução (" + saldo + ") do produto " + codigoProduto);
        }
    }

    @Transactional
    public DevolucaoParcial registrarDevolucao(Troca troca, String codigoProduto, BigDecimal quantidade) {
        DevolucaoParcial devolucao = new DevolucaoParcial();
        devolucao.setTroca(troca);
        devolucao.setNfVendaNumero(troca.getNfOrigemNumero());
        devolucao.setNfVendaSerie(troca.getNfOrigemSerie());
        devolucao.setNfVendaFilial(troca.getNfOrigemFilial());
        devolucao.setCodigoProduto(codigoProduto);
        devolucao.setQuantidade(quantidade);
        devolucao.setDataDevolucao(LocalDateTime.now());
        return repository.save(devolucao);
    }
}
