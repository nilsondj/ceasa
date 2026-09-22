package br.com.fastshop.gan.estoque.domain;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a MAT/ECADMAT no legado — cadastro central de produtos.
 * Ver docs-claude/data-model/05-catalogo-produtos-cadastros-tecnicos.md#mat e
 * docs-claude/business-rules/06a-cadastro-produto-mat.md / 06c-custo-reposicao-preco.md
 * (módulo Catálogo de Produtos, Fase 3).
 *
 * <p>Escopo: identificação/status básicos (usados pelo módulo Estoque) mais os campos de
 * ciclo de vida comercial e custo de reposição do módulo Catálogo de Produtos — não o
 * cadastro completo do legado (dimensões físicas, garantia estendida, tributação por linha,
 * ~50+ campos adicionais ficam fora desta primeira versão; ver
 * {@code br.com.fastshop.gan.catalogo}, pacote README).
 */
@Entity
@Table(name = "produto")
@Getter
@Setter
@NoArgsConstructor
public class Produto {

    @EmbeddedId
    private ProdutoId id;

    @Column(name = "descricao", nullable = false, length = 53)
    private String descricao;

    /** MAT.MTIP: "P" = produto simples, "A" = conjunto/kit. */
    @Column(name = "tipo_item", length = 1)
    private String tipoItem = "P";

    @Column(name = "ativo", nullable = false)
    private boolean ativo = true;

    /** MAT.MFLIN — "fora de linha": decisão comercial local (tela `CUST2_10` no legado), via
     *  {@code CicloVidaProdutoService}. Distinto de {@link #substituido}, que tem origem
     *  diferente (MDM) — ver Javadoc de {@code CicloVidaProdutoService}. */
    @Column(name = "fora_de_linha", nullable = false)
    private boolean foraDeLinha = false;

    /** MAT.DTFLIN — data em que {@link #foraDeLinha} foi marcado; limpa quando revertido. */
    @Column(name = "data_fora_de_linha")
    private LocalDate dataForaDeLinha;

    /** MAT.M_OLD — "substituído": ao contrário de {@link #foraDeLinha}, a origem legada é o
     *  MDM (cadastro corporativo), não uma tela local do GAN. */
    @Column(name = "substituido", nullable = false)
    private boolean substituido = false;

    /** MAT.MNEWCOD — SKU (fabricante+código) do produto substituto, quando {@link #foraDeLinha}
     *  ou {@link #substituido} apontam para outro item. Guardado como SKU bruto (não FK) porque
     *  o legado permite apontar para um produto ainda só na ficha de homologação, não em MAT. */
    @Column(name = "sku_produto_substituto", length = 14)
    private String skuProdutoSubstituto;

    /** MAT.MBLOQPE — bloqueio de pedido antecipado, 100% automático a partir do EDI de
     *  disponibilidade do fornecedor (nenhuma tela manual encontrada na Fase 2) — ver
     *  {@code CicloVidaProdutoService#atualizarBloqueioPedidoAntecipado}. */
    @Column(name = "bloqueio_pedido_antecipado", nullable = false)
    private boolean bloqueioPedidoAntecipado = false;

    /** MAT.MVPREP — custo de reposição "presente" (nominal, ou deflacionado por AVP quando a
     *  régua correspondente está ligada — ver {@code CustoReposicaoService}). */
    @Column(name = "custo_reposicao_presente", precision = 14, scale = 4)
    private BigDecimal custoReposicaoPresente;

    /** MAT.MVPREP_AVP — custo de reposição a valor presente (sempre deflacionado pelo fator de
     *  juros do pedido de compra). */
    @Column(name = "custo_reposicao_avp", precision = 14, scale = 4)
    private BigDecimal custoReposicaoAvp;

    /** MAT.MREPS — custo "presente" inflado pelo fator de giro/dias médios em estoque. */
    @Column(name = "custo_com_juros", precision = 14, scale = 4)
    private BigDecimal custoComJuros;

    /** MAT.MRT_ATU — custo do último documento de entrada processado (não ponderado/consolidado). */
    @Column(name = "custo_retido_atual", precision = 14, scale = 4)
    private BigDecimal custoRetidoAtual;

    /** MAT.MRT_ANT — valor anterior de {@link #custoRetidoAtual}; usado como rede de segurança
     *  quando o custo consolidado vem zerado/inválido (ver {@code CustoReposicaoService}). */
    @Column(name = "custo_retido_anterior", precision = 14, scale = 4)
    private BigDecimal custoRetidoAnterior;
}
