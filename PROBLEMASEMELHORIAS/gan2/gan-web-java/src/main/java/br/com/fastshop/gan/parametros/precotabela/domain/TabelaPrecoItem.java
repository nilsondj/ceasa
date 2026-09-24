package br.com.fastshop.gan.parametros.precotabela.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a uma linha de {@code FTABPR} — não é "uma tabela de preço por produto", mas uma
 * célula da matriz {@code BNUM} (tabela comercial) × {@code BFILIAL} (sub-tabela/canal) ×
 * {@code BCOD} (produto). Ver docs-claude/business-rules/08b-tabela-preco-celular.md, seção
 * "Visão geral: como o GAN gerencia múltiplas 'cópias' de uma mesma tabela de preço".
 *
 * <p>{@link #getAprovacao()} é mantido como {@code String} livre, não enum — o legado grava
 * valores heterogêneos (`"AUTOMATICO"`, `"ok"`, `"ok_cf.M"`, `"gan"`, ou o login do usuário quando
 * pendente) no mesmo campo {@code BAPROV}, e não há um domínio fechado documentado.
 */
@Entity
@Table(name = "tabela_preco_item", uniqueConstraints = @UniqueConstraint(columnNames = {"bnum", "bfilial", "bcod"}))
@Getter
@Setter
@NoArgsConstructor
public class TabelaPrecoItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** {@code BNUM} — número da tabela comercial (ex. "96" mestre, "92" e-commerce, "71/58/FI/PS"). */
    @Column(name = "bnum", nullable = false, length = 2)
    private String bnum;

    /** {@code BFILIAL} — sub-tabela/canal/filial (ex. "00" padrão, "75/76/77" ruas de estoque). */
    @Column(name = "bfilial", nullable = false, length = 2)
    private String bfilial;

    /** {@code BCOD}. */
    @Column(name = "bcod", nullable = false, length = 14)
    private String bcod;

    /** {@code true} quando o produto é um serviço — zera ICMS embutido e sempre auto-aprova. */
    @Column(name = "servico", nullable = false)
    private boolean servico;

    /** {@code BPRECO1} — preço de etiqueta. */
    @Column(name = "preco_etiqueta", precision = 15, scale = 2)
    private BigDecimal precoEtiqueta;

    /** {@code BPRECO2} — derivado de {@link #precoEtiqueta}, ver {@code RecalculoPrecoService}. */
    @Column(name = "preco_parcela2", precision = 15, scale = 2)
    private BigDecimal precoParcela2;

    /** {@code BPRECO3}. */
    @Column(name = "preco_parcela3", precision = 15, scale = 2)
    private BigDecimal precoParcela3;

    /** {@code BPRCAL} — preço calculado a partir da margem, antes de virar preço de etiqueta. */
    @Column(name = "preco_calculado", precision = 15, scale = 2)
    private BigDecimal precoCalculado;

    /** {@code BMARG}. */
    @Column(name = "margem", precision = 9, scale = 4)
    private BigDecimal margem;

    /** {@code BMARGL}. */
    @Column(name = "margem_limite", precision = 9, scale = 4)
    private BigDecimal margemLimite;

    /** {@code BGN} — percentual de ganho/markup. */
    @Column(name = "markup_ganho", precision = 9, scale = 4)
    private BigDecimal markupGanho;

    /** {@code BGNLIM}. */
    @Column(name = "limite_ganho", precision = 15, scale = 2)
    private BigDecimal limiteGanho;

    /** {@code BGERLIM} — piso: nunca pode ficar abaixo do custo. */
    @Column(name = "limite_gerencia", precision = 15, scale = 2)
    private BigDecimal limiteGerencia;

    /** {@code BVENLIM}. */
    @Column(name = "limite_venda", precision = 15, scale = 2)
    private BigDecimal limiteVenda;

    /** {@code BPRLIM}. */
    @Column(name = "limite_preco", precision = 15, scale = 2)
    private BigDecimal limitePreco;

    /** {@code BCOMISV} — comissão do vendedor, percentual. */
    @Column(name = "comissao_vendedor", precision = 9, scale = 4)
    private BigDecimal comissaoVendedor;

    /** {@code BALIQICM}. */
    @Column(name = "aliquota_icms", precision = 9, scale = 4)
    private BigDecimal aliquotaIcms;

    /** {@code BPRPROM}. */
    @Column(name = "preco_promocional", precision = 15, scale = 2)
    private BigDecimal precoPromocional;

    /** {@code BCPG} — condição de pagamento do preço regular (distinta da promocional, abaixo). */
    @Column(name = "condicao_pagamento", length = 4)
    private String condicaoPagamento;

    /** {@code BPROM_CPG}. */
    @Column(name = "cond_pagto_promocao", length = 4)
    private String condPagtoPromocao;

    /** {@code BPROM_JRS} — valor com juros da promoção, base para {@link #precoPromocional}. */
    @Column(name = "valor_juros_promocao", precision = 15, scale = 2)
    private BigDecimal valorJurosPromocao;

    /** {@code BDTIN}. */
    @Column(name = "vigencia_inicio")
    private LocalDate vigenciaInicio;

    /** {@code BDTEND}. */
    @Column(name = "vigencia_fim")
    private LocalDate vigenciaFim;

    /** {@code BAPROV} — ver Javadoc da classe. */
    @Column(name = "aprovacao", length = 40)
    private String aprovacao;

    /** {@code BUSER}. */
    @Column(name = "usuario_ultima_alteracao", length = 40)
    private String usuarioUltimaAlteracao;

    /** {@code BDTULTALT}. */
    @Column(name = "data_ultima_alteracao")
    private LocalDateTime dataUltimaAlteracao;
}
