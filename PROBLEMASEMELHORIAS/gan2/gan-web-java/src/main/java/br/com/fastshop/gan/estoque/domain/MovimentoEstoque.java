package br.com.fastshop.gan.estoque.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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
 * Corresponde a EMOVIMTO no legado — livro-razão de movimentações de estoque, imutável após
 * gravado (não é editado, só criado — reversões geram um novo movimento de sinal oposto, nunca
 * alteram um movimento existente).
 * Ver docs-claude/data-model/04-estoque-movimentacao-wms.md#emovimto e
 * docs-claude/business-rules/03a-movimentacao-fisica-estoque.md.
 *
 * <p>No legado, o índice correto (`MEMP+MFIL+MCOD+DTOS(MDT)`, ordem 03) era crítico para
 * performance — usar a ordem errada causava full table scan (ver AGENTS.md e Fase 1). Aqui isso
 * vira um índice composto explícito em {@code V2__estoque_schema.sql} sobre
 * {@code (estoque_id, data_movimento)} — mesma preocupação, resolvida de forma declarativa em
 * vez de depender do desenvolvedor lembrar de escolher o índice certo em cada tela.
 */
@Entity
@Table(name = "movimento_estoque")
@Getter
@Setter
@NoArgsConstructor
public class MovimentoEstoque {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "estoque_id", nullable = false)
    private Estoque estoque;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo", nullable = false, length = 30)
    private TipoMovimento tipo;

    /** Sempre positiva — o sinal do efeito no saldo vem de {@link TipoMovimento#incrementaSaldo()},
     *  não de um valor negativo aqui (evita o tipo de ambiguidade de sinal documentada no legado). */
    @Column(name = "quantidade", nullable = false, precision = 14, scale = 3)
    private BigDecimal quantidade;

    @Column(name = "custo_unitario", precision = 14, scale = 4)
    private BigDecimal custoUnitario;

    @Column(name = "data_movimento", nullable = false)
    private LocalDateTime dataMovimento;

    /** Documento de origem (nº de NF, pedido, ordem de transferência etc.) — equivalente ao
     *  padrão de "chave composta serializada" observado em vários pontos do legado. */
    @Column(name = "documento_referencia", length = 60)
    private String documentoReferencia;

    @Column(name = "usuario", length = 20)
    private String usuario;

    @Column(name = "observacao", length = 250)
    private String observacao;
}
