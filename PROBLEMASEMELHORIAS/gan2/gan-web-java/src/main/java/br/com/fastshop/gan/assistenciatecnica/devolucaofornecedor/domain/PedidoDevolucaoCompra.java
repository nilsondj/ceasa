package br.com.fastshop.gan.assistenciatecnica.devolucaofornecedor.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde ao cabeçalho de {@code PDEVCOMP} — Devolução de Compra ao Fornecedor. Criado dentro
 * do ramo {@code lPed_dev_compra} da função monolítica {@code emiss_nfcompl()}
 * (`emiss_nfcompl.prg:3284-3384`), fora do escopo desta reescrita (~4150 linhas cobrindo dezenas
 * de tipos de documento fiscal). Ver
 * docs-claude/business-rules/10a-assistencia-tecnica-devolucao-fornecedor.md, seção 9.1.
 *
 * <p><b>Decisão de design</b>: os valores fiscais ({@link #getValorIcms()} e demais) são recebidos
 * já calculados por quem chama {@code CriacaoPedidoDevolucaoCompraService} — o motor de cálculo
 * fiscal (ICMS/ICMS-ST/IPI/PIS/COFINS) embutido em `emiss_nfcompl()` não é modelado nesta
 * reescrita (mesmo motivo pelo qual Fiscal Saída foi integralmente adiada, ver README). Isso torna
 * o ciclo de vida do pedido (criação, reserva técnica, fechamento) portável sem depender do
 * cálculo fiscal em si.
 */
@Entity
@Table(name = "pedido_devolucao_compra")
@Getter
@Setter
@NoArgsConstructor
public class PedidoDevolucaoCompra {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Integer empresa;

    @Column(nullable = false, length = 6)
    private String filial;

    @Column(nullable = false, length = 20)
    private String fornecedor;

    /** {@code SCHAVEDOC} — referência cruzada ao documento de estoque de origem. */
    @Column(name = "chave_documento_estoque", length = 40)
    private String chaveDocumentoEstoque;

    /** {@code SFICHATEC} — mecanismo legado de vínculo único ficha↔pedido, código morto desde
     *  2012 (Fase 2) — mantido só para replicar a checagem de precedência do §9.3, passo 1. */
    @Column(name = "ficha_tecnica_unica_legado")
    private Long fichaTecnicaUnicaLegado;

    @Column(name = "valor_icms", precision = 15, scale = 2)
    private BigDecimal valorIcms;

    @Column(name = "valor_icms_st", precision = 15, scale = 2)
    private BigDecimal valorIcmsSt;

    @Column(name = "valor_ipi", precision = 15, scale = 2)
    private BigDecimal valorIpi;

    @Column(name = "valor_pis", precision = 15, scale = 2)
    private BigDecimal valorPis;

    @Column(name = "valor_cofins", precision = 15, scale = 2)
    private BigDecimal valorCofins;

    @Column(name = "valor_frete", precision = 15, scale = 2)
    private BigDecimal valorFrete;

    @Column(name = "valor_encargo_compra", precision = 15, scale = 2)
    private BigDecimal valorEncargoCompra;

    @Column(name = "data_criacao", nullable = false)
    private LocalDateTime dataCriacao;

    @Column(name = "numero_nota_fiscal")
    private Long numeroNotaFiscal;

    @Column(name = "serie_nota_fiscal", length = 4)
    private String serieNotaFiscal;

    @Column(nullable = false)
    private boolean fechado;

    @Column(name = "data_fechamento")
    private LocalDateTime dataFechamento;
}
