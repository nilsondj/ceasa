package br.com.fastshop.gan.fiscalsaida.domain;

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
 * Corresponde ao cabeçalho de {@code FRSAID} — nota fiscal de saída (venda, remessa, bonificação
 * etc.). Chave de consulta: {@code SEMP+SFIL+SNUMDOC+SSERIE} (índice 1). Ver
 * docs-claude/data-model/01-fiscal-saida.md § FRSAID e
 * docs-claude/business-rules/02a-emissao-nfe-venda.md.
 *
 * <p><b>Escopo desta primeira versão</b>: `FRSAID` tem ~120 campos no legado (dezenas de
 * flags de integração/logística/contabilização pouco documentados, muitos marcados
 * {@code [INFERÊNCIA]} até na Fase 1). Esta entidade traz o subconjunto que sustenta as regras de
 * negócio já documentadas nesta primeira leva (numeração/série, decisão de canal, identidade
 * fiscal básica) — mesmo princípio de "profundidade sobre amplitude" usado nos demais módulos.
 * Os campos de tributação (ICMS/ICMS-ST/DIFAL/FCP/PIS-COFINS/IBS-CBS) e de status SEFAZ
 * (`SCHAVE_NFE`/`CSTAT`/protocolo) chegam nas próximas extensões deste módulo (cálculo de
 * impostos e SEFAZ/cancelamento) — ver README.
 */
@Entity
@Table(name = "nota_fiscal_saida", uniqueConstraints =
        @UniqueConstraint(columnNames = {"empresa", "filial", "numero_documento", "serie"}))
@Getter
@Setter
@NoArgsConstructor
public class NotaFiscalSaida {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** {@code SEMP}. */
    @Column(nullable = false)
    private Integer empresa;

    /** {@code SFIL}. */
    @Column(nullable = false, length = 2)
    private String filial;

    /** {@code STIPDOC}. */
    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_documento", nullable = false, length = 4)
    private TipoDocumentoFiscal tipoDocumento;

    /** {@code SNUMDOC}. */
    @Column(name = "numero_documento", nullable = false)
    private Long numeroDocumento;

    /** {@code SSERIE}. */
    @Column(nullable = false, length = 2)
    private String serie;

    /** {@code SDTDOC}. */
    @Column(name = "data_documento", nullable = false)
    private LocalDate dataDocumento;

    /** {@code SCLI} — código do cliente (FK lógica para Pessoa). */
    @Column(name = "cliente_codigo", length = 20)
    private String clienteCodigo;

    /** {@code SVEND}. */
    @Column(name = "vendedor_codigo", length = 20)
    private String vendedorCodigo;

    /** {@code STAB}. */
    @Column(name = "tabela", length = 2)
    private String tabela;

    /** {@code SPED} — pedido de venda de origem. */
    @Column(name = "pedido_origem")
    private Long pedidoOrigem;

    /** {@code SCPGTO}. */
    @Column(name = "condicao_pagamento", length = 2)
    private String condicaoPagamento;

    /** {@code SMERC}. */
    @Column(name = "valor_mercadoria", precision = 16, scale = 2)
    private BigDecimal valorMercadoria;

    /** {@code SFRETE}. */
    @Column(name = "valor_frete", precision = 15, scale = 2)
    private BigDecimal valorFrete;

    /** {@code SDESPSRV}. */
    @Column(name = "valor_despesa_servico", precision = 15, scale = 2)
    private BigDecimal valorDespesaServico;

    @Enumerated(EnumType.STRING)
    @Column(name = "canal_emissao", length = 20)
    private CanalEmissaoFiscal canalEmissao;

    /** {@code SCANC}. */
    @Column(nullable = false)
    private boolean cancelada;

    /** {@code SUSER}, gravado pelo cancelamento — não confundir com o usuário de emissão. */
    @Column(name = "usuario_cancelamento", length = 20)
    private String usuarioCancelamento;

    /** {@code SDTSAI} — data de saída/expedição física; limpa (`null`) quando a nota é cancelada. */
    @Column(name = "data_saida")
    private LocalDate dataSaida;
}
