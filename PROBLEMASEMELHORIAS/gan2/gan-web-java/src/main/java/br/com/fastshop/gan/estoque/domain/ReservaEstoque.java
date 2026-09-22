package br.com.fastshop.gan.estoque.domain;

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
 * Corresponde a ESTOQRES no legado — reserva de estoque para pedido/venda futura.
 * Ver docs-claude/data-model/04-estoque-movimentacao-wms.md#estoqres e
 * docs-claude/business-rules/03c-custo-medio-reserva-inventario.md.
 *
 * <p>O legado tinha mais de 10 regras de expiração distintas por tipo/sessão/tabela/filial
 * (`res_tecn.prg`, parâmetro {@code GANREGUA._RESERVATECNICA} em horas). Esta primeira versão
 * simplifica para uma única política configurável ({@link #dataExpiracao} definida no momento da
 * criação, ver {@code ReservaEstoqueService}) — replicar as regras específicas por tipo de
 * reserva fica para quando esse nível de detalhe for necessário.
 */
@Entity
@Table(name = "reserva_estoque")
@Getter
@Setter
@NoArgsConstructor
public class ReservaEstoque {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "estoque_id", nullable = false)
    private Estoque estoque;

    @Column(name = "quantidade", nullable = false, precision = 14, scale = 3)
    private BigDecimal quantidade;

    @Column(name = "referencia_pedido", length = 60)
    private String referenciaPedido;

    @Column(name = "data_criacao", nullable = false)
    private LocalDateTime dataCriacao;

    @Column(name = "data_expiracao", nullable = false)
    private LocalDateTime dataExpiracao;

    @Column(name = "liberada", nullable = false)
    private boolean liberada = false;

    @Column(name = "data_liberacao")
    private LocalDateTime dataLiberacao;
}
