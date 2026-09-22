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
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a {@code FTROCAS_ORM} no legado — Ordem de Retirada/Coleta de Mercadoria:
 * logística reversa da coleta do produto devolvido na casa do cliente. Ver
 * docs-claude/data-model/03-trocas-devolucoes-garantias.md#ftrocas_orm e
 * docs-claude/business-rules/04a-nucleo-fluxo-trocas.md ("Geração de ORM").
 *
 * <p>Escopo desta primeira versão: não replica a emissão da NF fiscal "S2"/o vínculo com
 * pedido "TP" (troca por crédito usado como pagamento em nova venda) do legado — esses
 * dependem dos módulos Fiscal Saída e Vendas/PDV, ainda não implementados nesta reescrita.
 * {@link #vinculoCredito} existe só como campo de referência textual para quando esse
 * vínculo for modelado de verdade.
 */
@Entity
@Table(name = "ordem_coleta")
@Getter
@Setter
@NoArgsConstructor
public class OrdemColeta {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "troca_id", nullable = false)
    private Troca troca;

    @Column(length = 10)
    private String cliente;

    @Column(name = "endereco_coleta", length = 250)
    private String enderecoColeta;

    @Column(length = 60)
    private String transportadora;

    /** Frota própria Fast Shop vs. transportadora terceira — trocas.prg:18524-18583. */
    @Column(name = "frota_propria", nullable = false)
    private boolean frotaPropria;

    @Column(name = "data_geracao", nullable = false)
    private LocalDateTime dataGeracao;

    @Column(nullable = false)
    private boolean cancelada;

    @Column(name = "data_cancelamento")
    private LocalDateTime dataCancelamento;

    @Column(name = "usuario_cancelamento", length = 20)
    private String usuarioCancelamento;

    /** RKEYPED_TP/RKEYNF_TP simplificados — ver nota da classe. */
    @Column(name = "vinculo_credito", length = 40)
    private String vinculoCredito;
}
