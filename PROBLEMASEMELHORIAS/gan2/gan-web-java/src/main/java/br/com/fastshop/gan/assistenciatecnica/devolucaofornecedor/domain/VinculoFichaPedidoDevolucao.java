package br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a {@code PDEVFICHAT} — vínculo N:N entre um pedido de devolução de compra e as
 * fichas técnicas que ele fecha, o mecanismo que **substituiu** o antigo campo único
 * {@code PDEVCOMP->SFICHATEC} (código morto desde 2012). Ver
 * docs-claude/business-rules/10a-assistencia-tecnica-devolucao-fornecedor.md, seções 7.5 e 9.3.
 */
@Entity
@Table(name = "vinculo_ficha_pedido_devolucao")
@Getter
@Setter
@NoArgsConstructor
public class VinculoFichaPedidoDevolucao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "pedido_id", nullable = false)
    private Long pedidoId;

    @Column(name = "ficha_tecnica_id", nullable = false)
    private Long fichaTecnicaId;

    public VinculoFichaPedidoDevolucao(Long pedidoId, Long fichaTecnicaId) {
        this.pedidoId = pedidoId;
        this.fichaTecnicaId = fichaTecnicaId;
    }
}
