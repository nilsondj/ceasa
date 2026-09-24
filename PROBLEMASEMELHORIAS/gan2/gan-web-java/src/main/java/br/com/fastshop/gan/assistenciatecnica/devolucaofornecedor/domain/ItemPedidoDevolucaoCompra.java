package br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a {@code PDEVCOMPITENS} — item de um pedido de devolução de compra
 * (`emiss_nfcompl.prg:1998-2038`). Ver
 * docs-claude/business-rules/10a-assistencia-tecnica-devolucao-fornecedor.md, seção 9.1.
 *
 * <p>{@link #getCustoReposicaoSimples()}/{@link #getCustoReposicaoJuridico()}/
 * {@link #getCustoReposicaoAvp()} espelham as três variantes de custo já modeladas em
 * {@code CustoReposicaoService} (módulo Catálogo) — copiadas aqui como valores recebidos, não
 * recalculadas. {@link #getCodigoSituacaoTributaria()} ({@code RCODTRIB}) é recebido já resolvido
 * por {@code retCodSituacaoTributaria()}, não replicada nesta versão (ver README).
 */
@Entity
@Table(name = "item_pedido_devolucao_compra")
@Getter
@Setter
@NoArgsConstructor
public class ItemPedidoDevolucaoCompra {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pedido_id", nullable = false)
    private PedidoDevolucaoCompra pedido;

    @Column(name = "codigo_produto", nullable = false, length = 14)
    private String codigoProduto;

    @Column(nullable = false, precision = 14, scale = 3)
    private BigDecimal quantidade;

    /** {@code RCUST}. */
    @Column(name = "custo_reposicao_simples", precision = 15, scale = 4)
    private BigDecimal custoReposicaoSimples;

    /** {@code RCUSTF}. */
    @Column(name = "custo_reposicao_juridico", precision = 15, scale = 4)
    private BigDecimal custoReposicaoJuridico;

    /** {@code RCUST_AVP}. */
    @Column(name = "custo_reposicao_avp", precision = 15, scale = 4)
    private BigDecimal custoReposicaoAvp;

    @Column(name = "rateio_frete", precision = 15, scale = 2)
    private BigDecimal rateioFrete;

    @Column(precision = 15, scale = 2)
    private BigDecimal bonus;

    /** {@code RCODTRIB}. */
    @Column(name = "codigo_situacao_tributaria", length = 10)
    private String codigoSituacaoTributaria;
}
