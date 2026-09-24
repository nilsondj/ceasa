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
import java.util.Objects;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Corresponde a {@code FCADCEL} — cadastro de plano de operadora de celular, alimentado pela
 * importação de arquivo "PriceZ" (Opção 1, `Imp_Planos()`). Ver {@code ImportacaoPlanoCelularService}
 * e docs-claude/business-rules/08b-tabela-preco-celular.md, seção "FTABCEL"/"imp_celular.prg".
 *
 * <p><b>Simplificação deliberada</b>: {@code ECOD}/{@code EVPC}/{@code ESEQ} — campos que o
 * legado zera incondicionalmente a cada importação de plano (uso exclusivo de outra tela não
 * coberta neste levantamento) — não são modelados aqui.
 */
@Entity
@Table(name = "plano_celular")
@Getter
@Setter
@NoArgsConstructor
public class PlanoCelular {

    @EmbeddedId
    private Chave chave;

    @Column(name = "ativo", nullable = false)
    private boolean ativo;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_plano", nullable = false, length = 10)
    private TipoPlanoCelular tipoPlano;

    /** {@code ETECEL} — significado de negócio não confirmado pela Fase 2, ver README. */
    @Column(name = "tecel", nullable = false)
    private boolean tecel;

    @Enumerated(EnumType.STRING)
    @Column(name = "modalidade", nullable = false, length = 30)
    private ModalidadePlanoCelular modalidade;

    @Column(name = "valor_plano", nullable = false, precision = 12, scale = 2)
    private BigDecimal valorPlano;

    public PlanoCelular(String operadora, String tipoPlanoOperadora) {
        this.chave = new Chave(operadora, tipoPlanoOperadora);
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
        /** {@code EOPER}. */
        @Column(name = "operadora", length = 10)
        private String operadora;
        /** {@code ETIP} — código do plano no arquivo, não confundir com {@code PrecoCelular#getCodigoPlanoTecnico()}. */
        @Column(name = "tipo_plano_operadora", length = 12)
        private String tipoPlanoOperadora;

        public Chave(String operadora, String tipoPlanoOperadora) {
            this.operadora = Objects.requireNonNull(operadora);
            this.tipoPlanoOperadora = Objects.requireNonNull(tipoPlanoOperadora);
        }
    }
}
