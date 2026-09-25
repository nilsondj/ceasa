package br.com.fastshop.gan.fiscalentrada.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import java.time.LocalDate;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde ao cabeçalho de {@code ERENT} — nota fiscal de ENTRADA (compra, devolução de venda,
 * remessa/retorno etc.), o equivalente de entrada da {@code FRSAID} de saída. Chave de negócio:
 * {@code TEMP+TFIL+TDOCINT} ("remito", índice 1). Apesar do nome da tabela começar com "ER", o
 * prefixo real de campo é {@code T} (histórico: "Terceiro") — ver
 * docs-claude/data-model/02-fiscal-entrada-edi-compras.md § ERENT.
 *
 * <p><b>Escopo desta primeira leva</b>: {@code ERENT} tem mais de 100 campos (dezenas de tributos
 * de reforma/DIFAL/FCP/IBS-CBS pouco documentados). Esta entidade traz o subconjunto que sustenta
 * as regras de fluxo de entrada, duplicidade e vínculo com devolução de venda desta primeira leva
 * — mesmo princípio de "profundidade sobre amplitude" usado no restante do pipeline. Cálculo
 * tributário de item (ICMS/ST/PIS-COFINS de `ERECOMP`) fica para uma extensão futura.
 */
@Entity
@Table(name = "nota_fiscal_entrada", uniqueConstraints =
        @UniqueConstraint(columnNames = {"empresa", "filial", "documento_interno"}))
@Getter
@Setter
@NoArgsConstructor
public class NotaFiscalEntrada {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** {@code TEMP}. */
    @Column(nullable = false)
    private Integer empresa;

    /** {@code TFIL}. */
    @Column(nullable = false, length = 2)
    private String filial;

    /** {@code TTIPDOC}. */
    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_documento", nullable = false, length = 2)
    private TipoDocumentoEntrada tipoDocumento;

    /** {@code TDOCINT} — número do documento interno sequencial ("remito"). */
    @Column(name = "documento_interno", nullable = false)
    private Long documentoInterno;

    /** {@code TDTINT}. */
    @Column(name = "data_interna")
    private LocalDate dataInterna;

    /** {@code TDOCEXT} — número fiscal do documento (NF do fornecedor ou de devolução). */
    @Column(name = "documento_externo")
    private Long documentoExterno;

    /** {@code TSERIE}. */
    @Column(length = 2)
    private String serie;

    /** {@code TDOCFAT} — NF de venda original sendo devolvida (referência a {@code FRSAID}), só em DV. */
    @Column(name = "documento_faturamento")
    private Long documentoFaturamento;

    /** {@code TSERIE_FAT}. */
    @Column(name = "serie_faturamento", length = 2)
    private String serieFaturamento;

    /** {@code TFILFAT}. */
    @Column(name = "filial_faturamento", length = 2)
    private String filialFaturamento;

    /** {@code TNOP} — CFOP/natureza de operação. */
    @Column(length = 5)
    private String cfop;

    /** {@code TFOR} — fornecedor/cliente (referência lógica a {@code Pessoa}). */
    @Column(name = "fornecedor_codigo", length = 20)
    private String fornecedorCodigo;

    /** {@code TMERC}. */
    @Column(name = "valor_mercadoria", precision = 16, scale = 2)
    private BigDecimal valorMercadoria;

    /** {@code TCANCEL}. */
    @Column(nullable = false)
    private boolean cancelada;

    /** {@code TUSER}. */
    @Column(length = 20)
    private String usuario;

    /** {@code TEMISINT} — {@code true} = NFe emitida internamente (sujeita a cancelamento SEFAZ). */
    @Column(name = "emitida_internamente", nullable = false)
    private boolean emitidaInternamente;

    /** {@code TCHAVE_NFE}. */
    @Column(name = "chave_nfe", length = 44)
    private String chaveNfe;
}
