package br.com.fastshop.gan.estoque.domain;

import br.com.fastshop.gan.cadastros.domain.Empresa;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumns;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a ESTOQ no legado — saldo de estoque por empresa/filial/produto.
 * Ver docs-claude/data-model/04-estoque-movimentacao-wms.md#estoq e
 * docs-claude/business-rules/03a-movimentacao-fisica-estoque.md.
 *
 * <p><b>Fidelidade importante herdada da Fase 1:</b> o legado distingue {@code EQTE_INI}
 * (saldo de abertura do período/fechamento mensal) de {@code EQTE_ATU} (saldo corrente) — somar
 * {@code EQTE_ATU} com o total de {@code EMOVIMTO} do período duplica quantidade. Replicado aqui
 * como {@link #quantidadeInicial} vs. {@link #quantidadeAtual}: a conciliação
 * ({@code ConciliacaoEstoqueService}) deve comparar {@code quantidadeInicial + soma dos
 * movimentos} contra {@code quantidadeAtual}, nunca somar os movimentos diretamente a
 * {@code quantidadeAtual}.
 *
 * <p>Escopo desta primeira versão: não replica as ~20 colunas de localização física por "rua"
 * do legado (`ELOCI`, `ELOCJ`, ... `ELOCX`) — apenas o saldo agregado. Localização física fica
 * para uma iteração futura, se o WMS entrar em escopo.
 */
@Entity
@Table(name = "estoque", uniqueConstraints = {
        @UniqueConstraint(columnNames = {"empresa_codigo", "empresa_filial", "produto_fabricante", "produto_codigo"})
})
@Getter
@Setter
@NoArgsConstructor
public class Estoque {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumns({
            @JoinColumn(name = "empresa_codigo", referencedColumnName = "codigo"),
            @JoinColumn(name = "empresa_filial", referencedColumnName = "filial")
    })
    private Empresa empresa;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumns({
            @JoinColumn(name = "produto_fabricante", referencedColumnName = "fabricante"),
            @JoinColumn(name = "produto_codigo", referencedColumnName = "codigo")
    })
    private Produto produto;

    /** Saldo de abertura do período corrente (ESTOQ.EQTE_INI). */
    @Column(name = "quantidade_inicial", nullable = false, precision = 14, scale = 3)
    private BigDecimal quantidadeInicial = BigDecimal.ZERO;

    /** Saldo corrente (ESTOQ.EQTE_ATU) — atualizado a cada movimento via
     *  {@code MovimentoEstoqueService}, nunca diretamente. */
    @Column(name = "quantidade_atual", nullable = false, precision = 14, scale = 3)
    private BigDecimal quantidadeAtual = BigDecimal.ZERO;

    /** Soma das reservas ativas (não expiradas) — ver {@code ReservaEstoqueService}. */
    @Column(name = "quantidade_reservada", nullable = false, precision = 14, scale = 3)
    private BigDecimal quantidadeReservada = BigDecimal.ZERO;

    /** Custo médio ponderado móvel — recalculado a cada {@link TipoMovimento#ENTRADA}. */
    @Column(name = "custo_medio", precision = 14, scale = 4)
    private BigDecimal custoMedio = BigDecimal.ZERO;

    @Column(name = "data_ultima_atualizacao")
    private LocalDateTime dataUltimaAtualizacao;

    @Version
    @Column(name = "versao")
    private Long versao;

    /** Quantidade efetivamente disponível para reserva/venda (saldo menos já reservado). */
    public BigDecimal getQuantidadeDisponivel() {
        return quantidadeAtual.subtract(quantidadeReservada);
    }
}
