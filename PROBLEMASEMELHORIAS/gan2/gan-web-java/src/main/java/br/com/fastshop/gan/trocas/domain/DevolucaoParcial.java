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
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a {@code FRSDV} no legado — registra cada devolução parcial de um item de uma
 * NF de venda, permitindo calcular o saldo ainda disponível para nova devolução/troca
 * (equivalente a {@code verif_s2()} em {@code trocas.prg}). Ver
 * docs-claude/data-model/03-trocas-devolucoes-garantias.md#frsdv.
 */
@Entity
@Table(name = "devolucao_parcial")
@Getter
@Setter
@NoArgsConstructor
public class DevolucaoParcial {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "nf_venda_numero", nullable = false, length = 10)
    private String nfVendaNumero;

    @Column(name = "nf_venda_serie", nullable = false, length = 4)
    private String nfVendaSerie;

    @Column(name = "nf_venda_filial", nullable = false, length = 6)
    private String nfVendaFilial;

    @Column(name = "codigo_produto", nullable = false, length = 14)
    private String codigoProduto;

    @Column(nullable = false, precision = 9, scale = 3)
    private BigDecimal quantidade;

    @Column(name = "data_devolucao", nullable = false)
    private LocalDateTime dataDevolucao;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "troca_id")
    private Troca troca;
}
