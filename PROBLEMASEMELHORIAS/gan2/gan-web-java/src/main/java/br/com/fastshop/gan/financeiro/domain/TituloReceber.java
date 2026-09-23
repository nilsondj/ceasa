package br.com.fastshop.gan.financeiro.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.LocalDate;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a um registro de {@code TCREC} no legado — título de contas a receber. Valor
 * negativo ({@code valor < 0}) representa um crédito de devolução/troca/nota de crédito, não uma
 * dívida do cliente. Ver docs-claude/data-model/07-financeiro-receber-carne.md e
 * docs-claude/business-rules/07a-contas-receber-liberacao-credito.md.
 *
 * <p><b>Simplificação deliberada desta primeira versão:</b> modela só os campos usados pelos
 * fluxos de liberação de crédito, baixa manual, estorno PIX e transferência de titularidade — o
 * domínio completo de {@code TCREC} (boletos, carnê, encargos detalhados por parcela) fica fora,
 * ver README.
 */
@Entity
@Table(name = "titulo_receber")
@Getter
@Setter
@NoArgsConstructor
public class TituloReceber {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Integer empresa;

    @Column(nullable = false, length = 6)
    private String filial;

    /** TCREC.RNF / número do documento. */
    @Column(name = "numero_documento", nullable = false, length = 10)
    private String numeroDocumento;

    @Column(nullable = false, length = 4)
    private String serie;

    /** TCREC.RDOCTIP — usado por {@code CreditoElegibilidadeService} para checar as réguas
     *  {@code _NOTADEVCREDITO}/{@code _SERVICOSDEV}/{@code _NFVENDA_CLI}. */
    @Column(name = "tipo_documento", nullable = false, length = 10)
    private String tipoDocumento;

    @Column(name = "codigo_cliente", nullable = false, length = 10)
    private String codigoCliente;

    /** TCREC.RTAB — tabela de preço da NF, usada na checagem de alçada de liberação. */
    @Column(nullable = false, length = 4)
    private String tabela;

    /** TCREC.RVAL — negativo para crédito de devolução. */
    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal valor;

    /** TCREC.RVALPG — valor já pago/aplicado na baixa (mesmo sinal de {@link #valor}). */
    @Column(name = "valor_pago", precision = 14, scale = 2)
    private BigDecimal valorPago = BigDecimal.ZERO;

    @Column(precision = 14, scale = 2)
    private BigDecimal juros = BigDecimal.ZERO;

    @Column(precision = 14, scale = 2)
    private BigDecimal desconto = BigDecimal.ZERO;

    @Column(name = "encargo_cobrado", precision = 14, scale = 2)
    private BigDecimal encargoCobrado = BigDecimal.ZERO;

    @Column(name = "encargo_pago", precision = 14, scale = 2)
    private BigDecimal encargoPago = BigDecimal.ZERO;

    @Column(name = "data_emissao", nullable = false)
    private LocalDate dataEmissao;

    @Column(name = "data_vencimento", nullable = false)
    private LocalDate dataVencimento;

    @Column(name = "data_pagamento")
    private LocalDate dataPagamento;

    @Column(name = "data_baixa")
    private LocalDate dataBaixa;

    /** TCREC.RBAIX. */
    @Column(nullable = false)
    private boolean baixado;

    /** TCREC.RUSERBX — vazio = elegível para nova reserva/liberação; {@code "site"} = reserva
     *  fraca do e-commerce; {@code "FINANC."} = baixa automática de estorno PIX (reaproveitamento
     *  de valor sentinela já documentado na Fase 2 — ver Javadoc de {@code EstornoPixService}). */
    @Column(name = "usuario_baixa", length = 20)
    private String usuarioBaixa;

    @Column(length = 250)
    private String instrucao;

    /** TCREC.RTRANSACAO — vínculo com integração de frete (TERRALIB/TERRAINHD), fora de escopo
     *  nesta primeira versão; mantido só para não quebrar o critério de "bloqueada" de outros
     *  fluxos que venham a ler este campo. */
    @Column(length = 40)
    private String transacao;

    @Version
    private Long versao;

    /** TCREC.RUSERBX vazio — condição usada por várias regras de elegibilidade/transferência. */
    public boolean isUsuarioBaixaVazio() {
        return usuarioBaixa == null || usuarioBaixa.isBlank();
    }
}
