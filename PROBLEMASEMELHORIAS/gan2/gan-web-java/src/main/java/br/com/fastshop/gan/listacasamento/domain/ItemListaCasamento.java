package br.com.fastshop.gan.listacasamento.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a um item de {@code LSTCASAM}. Ver {@code AutorizacaoFaturamentoService} e
 * docs-claude/business-rules/11a-lista-casamento-ciclo-vida.md, seções 3 e 5.
 *
 * <p><b>{@code NTAB = "LC"} não é um placeholder</b> — permanece fixo durante todo o ciclo de
 * vida do item (achado da Fase 2, §3, que refuta a hipótese da Fase 1 de que mudaria para a
 * tabela real na compra); é {@link #getPedidoVenda()}/{@link #getNotaFiscalVenda()} que indicam se
 * o item já foi comprado, não {@code NTAB}.
 */
@Entity
@Table(name = "item_lista_casamento")
@Getter
@Setter
@NoArgsConstructor
public class ItemListaCasamento {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lista_id", nullable = false)
    private ListaCasamento lista;

    @Column(name = "codigo_produto", nullable = false, length = 14)
    private String codigoProduto;

    /** {@code NTAB} — sempre {@code "LC"}, ver Javadoc da classe. */
    @Column(name = "tabela", nullable = false, length = 2)
    private String tabela = "LC";

    /** {@code NPRES} — código de quem efetivamente pagou o presente; vazio até a compra. */
    @Column(name = "codigo_presenteador", length = 20)
    private String codigoPresenteador;

    /** {@code NPED}. */
    @Column(name = "pedido_venda")
    private Long pedidoVenda;

    /** {@code NNF}. */
    @Column(name = "nota_fiscal_venda")
    private Long notaFiscalVenda;

    /** {@code NAF} — número da Autorização de Faturamento. */
    @Column(name = "af")
    private Long af;

    /** {@code NNFREM} — nota de remessa final; preenchida = item já retirado. */
    @Column(name = "nota_fiscal_remessa")
    private Long notaFiscalRemessa;

    /** {@code NNFDV} — nota fiscal de devolução; usada por {@code CapturaAfService} (11b). */
    @Column(name = "nota_fiscal_devolvida")
    private Long notaFiscalDevolvida;

    /** {@code NSEQ} — sequência do item dentro da lista, usada para vínculo com o site (11b). */
    @Column(name = "sequencia")
    private Integer sequencia;

    /** {@code NFAZ_RB} — libera o item para separação/expedição. */
    @Column(name = "autorizacao_efetivada", nullable = false)
    private boolean autorizacaoEfetivada;

    /** {@code NAVULSO} — gravado sempre {@code true} por todo caminho de efetivação de AF (achado da Fase 2, §11.1). */
    @Column(name = "avulso", nullable = false)
    private boolean avulso;
}
