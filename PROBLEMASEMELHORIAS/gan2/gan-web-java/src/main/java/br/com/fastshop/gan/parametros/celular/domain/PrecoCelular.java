package br.com.fastshop.gan.parametros.celular.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a {@code FTABCEL} — preço de aparelho/chip por tabela de venda, produto, operadora e
 * plano, com rebate financeiro. Ver {@code ImportacaoPrecoCelularService} e
 * docs-claude/business-rules/08b-tabela-preco-celular.md, seções "FTABCEL" e "Opção 2 —
 * Imp_PrecoCelPlanos()".
 *
 * <p><b>Correção de nomenclatura em relação ao data-model</b>: {@link #getCodigoPlanoTecnico()}
 * ({@code CCODPLA}) **não** é o código de negócio do plano (esse é {@link #getTipoPlanoOperadora()}
 * / {@code CTIP}) — é uma sequência técnica interna gerada na criação do registro
 * ({@code pegaid("ftabcel")}, truncada a 6 dígitos), sem significado de domínio. Ver
 * {@code GeradorCodigoPlanoTecnicoService}.
 *
 * <p><b>Replicação literal não corrigida</b>: {@code CDTCAD} é sobrescrita com a data corrente em
 * **todo** update (não só na criação), apesar do nome sugerir "data de cadastro original" — o
 * legado grava {@code DATE()} incondicionalmente. Replicado tal como está (ver decisão de design
 * no README).
 */
@Entity
@Table(name = "preco_celular")
@Getter
@Setter
@NoArgsConstructor
public class PrecoCelular {

    @EmbeddedId
    private Chave chave;

    /** {@code CCODPLA} — sequência técnica, não campo de domínio. */
    @Column(name = "codigo_plano_tecnico", nullable = false, length = 6)
    private String codigoPlanoTecnico;

    @Column(name = "preco", nullable = false, precision = 12, scale = 2)
    private BigDecimal preco;

    @Column(name = "data_inicio", nullable = false)
    private LocalDate dataInicio;

    @Column(name = "data_fim", nullable = false)
    private LocalDate dataFim;

    @Column(name = "rebate_financeiro", nullable = false, precision = 8, scale = 2)
    private BigDecimal rebateFinanceiro;

    @Column(name = "ativo", nullable = false)
    private boolean ativo;

    @Column(name = "condicao_pagamento", nullable = false, length = 2)
    private String condicaoPagamento;

    @Enumerated(EnumType.STRING)
    @Column(name = "modalidade", nullable = false, length = 30)
    private ModalidadePlanoCelular modalidade;

    @Column(name = "usuario", nullable = false, length = 10)
    private String usuario = "PRICEZ";

    @Column(name = "data_cadastro", nullable = false)
    private LocalDate dataCadastro;

    /** {@code CCODREB} — código de rebate vinculado, usado pela desativação por esgotamento. */
    @Column(name = "codigo_rebate", length = 20)
    private String codigoRebate;

    public PrecoCelular(String tabela, String produto, String operadora, String tipoPlanoOperadora) {
        this.chave = new Chave(tabela, produto, operadora, tipoPlanoOperadora);
    }

    public String getTabela() {
        return chave.tabela;
    }

    public String getProduto() {
        return chave.produto;
    }

    public String getOperadora() {
        return chave.operadora;
    }

    public String getTipoPlanoOperadora() {
        return chave.tipoPlanoOperadora;
    }

    @Embeddable
    @EqualsAndHashCode
    @NoArgsConstructor
    public static class Chave implements Serializable {
        /** {@code CTAB}. */
        @Column(name = "tabela", length = 2)
        private String tabela;
        /** {@code CCOD}. */
        @Column(name = "produto", length = 14)
        private String produto;
        /** {@code COPER}. */
        @Column(name = "operadora", length = 10)
        private String operadora;
        /** {@code CTIP} — código de negócio do plano (não confundir com {@code CCODPLA}). */
        @Column(name = "tipo_plano_operadora", length = 12)
        private String tipoPlanoOperadora;

        public Chave(String tabela, String produto, String operadora, String tipoPlanoOperadora) {
            this.tabela = Objects.requireNonNull(tabela);
            this.produto = Objects.requireNonNull(produto);
            this.operadora = Objects.requireNonNull(operadora);
            this.tipoPlanoOperadora = Objects.requireNonNull(tipoPlanoOperadora);
        }
    }
}
