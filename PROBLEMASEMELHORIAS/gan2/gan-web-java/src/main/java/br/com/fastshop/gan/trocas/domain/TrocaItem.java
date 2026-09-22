package br.com.fastshop.gan.trocas.domain;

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
 * Corresponde a {@code FTROCAS_CP} no legado — item da ficha de troca/devolução: liga um
 * produto da NF original ({@code CNF*}) ao produto devolvido/trocado ({@code CDV*}). Ver
 * docs-claude/data-model/03-trocas-devolucoes-garantias.md#ftrocas_cp.
 */
@Entity
@Table(name = "troca_item")
@Getter
@Setter
@NoArgsConstructor
public class TrocaItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "troca_id", nullable = false)
    private Troca troca;

    /** CNFCOD — código do produto na NF de venda original. */
    @Column(name = "codigo_produto_original", nullable = false, length = 14)
    private String codigoProdutoOriginal;

    /** CNFUNIT. */
    @Column(name = "valor_unitario_original", precision = 14, scale = 2)
    private BigDecimal valorUnitarioOriginal;

    /** CDVCOD — código do produto de devolução; difere do original só quando há troca por
     *  produto diferente (nulo = devolução do mesmo produto). */
    @Column(name = "codigo_produto_devolucao", length = 14)
    private String codigoProdutoDevolucao;

    /** CDVUNIT. */
    @Column(name = "valor_unitario_devolucao", precision = 14, scale = 2)
    private BigDecimal valorUnitarioDevolucao;

    /** CQTE. */
    @Column(nullable = false, precision = 9, scale = 3)
    private BigDecimal quantidade;
}
